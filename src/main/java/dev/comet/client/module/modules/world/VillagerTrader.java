package dev.comet.client.module.modules.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.comet.client.CometClient;
import dev.comet.client.command.CommandManager;
import dev.comet.client.config.WorldStore;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.pathing.Goal;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.setting.StringSetting;
import dev.comet.client.util.ChatUtil;
import dev.comet.client.util.ContainerAccess;
import dev.comet.client.util.InvUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.*;

/**
 * Trading errands: takes trade goods from an input chest, trades them with villagers
 * until they're out of stock or the goods run out, refills from the chest, and puts
 * what it gets (emeralds by default) into an output chest. Only trades paid entirely
 * with {@code Pay Items} and producing one of the {@code Buy Items} are made. Chests and
 * villagers are marked with {@code .trade} and saved per world.
 */
public class VillagerTrader extends Module {
    private enum Step { FETCH, TRADE, STORE, RETURN }

    private static final int RESULT_SLOT = 2;
    /** Inventory slots kept free for trade results when fetching goods. */
    private static final int FREE_SLOTS = 2;

    private final StringSetting payItems = string("Pay Items", "Comma-separated item ids that may be traded away.",
            "paper,wheat,carrot,potato,beetroot,pumpkin,melon,stick,string,coal,rotten_flesh,feather,flint,leather,glass_pane");
    private final StringSetting buyItems = string("Buy Items", "Only make trades that give one of these item ids (empty: any).", "emerald");
    private final NumberSetting range = number("Villager Range", "How far to look for villagers when none are marked.", 16, 4, 48, 1);

    private BlockPos input, output;
    private final List<UUID> marked = new ArrayList<>();
    /** World key the setup above belongs to, or null before one is loaded. */
    private String setupWorld;

    private final ContainerAccess containers = new ContainerAccess();
    private Step step, afterStore;
    private List<Villager> villagers;
    private int villagerIndex, offerIndex;
    /** Uses of the selected offer before the last take, to see whether anything was traded. */
    private int usesBefore = -1;
    private boolean villagerSeen;
    /** Items some villager will take, learned from the last round's trade menus; null until known. */
    private Set<Item> wanted;
    private final Set<Item> roundWanted = new HashSet<>();
    private final Set<Item> results = new HashSet<>();
    private int trades, roundTrades;
    /** Trade goods taken from the input chest that haven't been traded or returned. */
    private int borrowed;
    private boolean inputEmpty;

    public VillagerTrader() { super("Villager Trader", "Trades items from a chest with villagers and stores what you get.", Category.WORLD); }

    // ---- setup used by .trade ------------------------------------------------

    public void setInput(BlockPos pos) { syncSetup(); input = pos; saveSetup(); }
    public void setOutput(BlockPos pos) { syncSetup(); output = pos; saveSetup(); }
    public BlockPos getInput() { syncSetup(); return input; }
    public BlockPos getOutput() { syncSetup(); return output; }
    public List<UUID> getVillagers() { syncSetup(); return List.copyOf(marked); }

    /** Adds or removes a villager; returns true if it was added. */
    public boolean toggleVillager(Villager villager) {
        syncSetup();
        boolean added = !marked.remove(villager.getUUID());
        if (added) marked.add(villager.getUUID());
        saveSetup();
        return added;
    }

    public void clear() {
        syncSetup();
        input = output = null;
        marked.clear();
        saveSetup();
    }

    // ---- lifecycle -----------------------------------------------------------

    @Override
    protected void onEnable() {
        step = Step.FETCH;
        villagers = null;
        wanted = null;
        results.clear();
        trades = borrowed = 0;
        containers.reset();
    }

    @Override
    protected void onDisable() {
        if (mc.player == null) return;
        Pathfinder pathfinder = pathfinder();
        if (pathfinder.isEnabled() && pathfinder.getGoal() instanceof Goal.Near) pathfinder.setEnabled(false);
        containers.close();
    }

    @Override
    public void onTick() {
        String world = setupWorld;
        syncSetup();
        if (world != null && !world.equals(setupWorld)) {
            fail("Stopped: you left the world this setup belongs to.");
            return;
        }
        if (input == null) {
            fail("Look at the chest with the trade goods and type %strade input first.", CommandManager.getPrefix());
            return;
        }
        if (pathfinder().isEnabled()) return; // walking somewhere

        switch (step) {
            case FETCH -> fetch();
            case TRADE -> trade();
            case STORE -> store();
            case RETURN -> giveBack();
        }
    }

    // ---- steps ---------------------------------------------------------------

    /** Returns goods nobody wants, then takes goods villagers will buy. */
    private void fetch() {
        AbstractContainerMenu menu = access(input);
        if (menu == null) return;
        Set<Item> pay = InvUtil.parseItems(payItems.get());
        Set<Item> take = wanted != null ? wanted : pay;

        for (Slot slot : menu.slots) {
            Item item = slot.getItem().getItem();
            if (borrowed > 0 && InvUtil.isPlayerSlot(slot) && pay.contains(item) && !take.contains(item)) moveBack(menu, slot, pay);
        }
        for (Slot slot : menu.slots) {
            if (InvUtil.isPlayerSlot(slot) || !take.contains(slot.getItem().getItem())) continue;
            if (InvUtil.freeSlots() <= FREE_SLOTS) break;
            int before = InvUtil.count(pay);
            InvUtil.quickMove(menu, slot);
            borrowed += InvUtil.count(pay) - before;
        }
        inputEmpty = true;
        for (Slot slot : menu.slots) {
            if (!InvUtil.isPlayerSlot(slot) && take.contains(slot.getItem().getItem())) inputEmpty = false;
        }

        if (InvUtil.count(take) == 0) {
            returnBorrowed(menu, pay);
            containers.close();
            if (!inputEmpty) fail("Your inventory is full.");
            else finish(wanted != null && wanted.isEmpty() ? "the villagers want nothing more" : "nothing left to trade");
            return;
        }
        containers.close();

        villagers = findVillagers();
        if (villagers.isEmpty()) {
            fail("No villagers found. Mark some with %strade villager or move closer.", CommandManager.getPrefix());
            return;
        }
        villagerIndex = offerIndex = 0;
        usesBefore = -1;
        villagerSeen = false;
        roundTrades = 0;
        roundWanted.clear();
        step = Step.TRADE;
    }

    /** Works through each villager's offers, one action per tick. */
    private void trade() {
        if (villagerIndex >= villagers.size()) {
            wanted = new HashSet<>(roundWanted);
            afterStore = roundTrades > 0 ? Step.FETCH : Step.RETURN;
            step = Step.STORE;
            return;
        }
        Villager villager = villagers.get(villagerIndex);
        AbstractContainerMenu opened = containers.open(villager);
        if (opened == null) {
            if (containers.error() != null) {
                ChatUtil.info("Skipping a villager: %s", containers.error());
                nextVillager();
            }
            return;
        }
        if (!(opened instanceof MerchantMenu menu)) {
            nextVillager();
            return;
        }

        Set<Item> pay = InvUtil.parseItems(payItems.get());
        Set<Item> buy = InvUtil.parseItems(buyItems.get());
        List<MerchantOffer> offers = menu.getOffers();
        if (!villagerSeen) {
            villagerSeen = true;
            for (MerchantOffer offer : offers) {
                if (acceptable(offer, pay, buy)) {
                    roundWanted.add(offer.getCostA().getItem());
                    if (!offer.getCostB().isEmpty()) roundWanted.add(offer.getCostB().getItem());
                }
            }
        }
        Slot result = menu.getSlot(RESULT_SLOT);

        if (usesBefore >= 0 && offerIndex < offers.size()) {
            int done = offers.get(offerIndex).getUses() - usesBefore;
            usesBefore = -1;
            if (done <= 0 && result.hasItem()) { // the result had nowhere to go
                afterStore = Step.TRADE;
                step = Step.STORE;
                containers.close();
                villagerSeen = false;
                return;
            }
            trades += done;
            roundTrades += done;
            MerchantOffer offer = offers.get(offerIndex);
            borrowed = Math.max(0, borrowed - done * (offer.getCostA().getCount() + offer.getCostB().getCount()));
        }
        if (result.hasItem()) {
            usesBefore = offers.get(offerIndex).getUses();
            results.add(result.getItem().getItem());
            InvUtil.quickMove(menu, result);
            return;
        }

        while (offerIndex < offers.size() && !(acceptable(offers.get(offerIndex), pay, buy) && affordable(menu, offers.get(offerIndex)))) {
            offerIndex++;
        }
        if (offerIndex >= offers.size()) {
            nextVillager();
            return;
        }
        // Fill the payment slots exactly like clicking the trade in the villager's menu.
        menu.setSelectionHint(offerIndex);
        menu.tryMoveItems(offerIndex);
        mc.getConnection().send(new ServerboundSelectTradePacket(offerIndex));
        if (!result.hasItem()) offerIndex++;
    }

    /** Puts trade results in the output chest. */
    private void store() {
        AbstractContainerMenu menu = access(output != null ? output : input);
        if (menu == null) return;
        Set<Item> pay = InvUtil.parseItems(payItems.get());
        boolean full = false;
        for (Slot slot : menu.slots) {
            Item item = slot.getItem().getItem();
            if (InvUtil.isPlayerSlot(slot) && results.contains(item) && !pay.contains(item)) InvUtil.quickMove(menu, slot);
        }
        for (Slot slot : menu.slots) {
            Item item = slot.getItem().getItem();
            if (InvUtil.isPlayerSlot(slot) && results.contains(item) && !pay.contains(item)) full = true;
        }
        containers.close();
        if (full) {
            fail("The output chest is full.");
            return;
        }
        step = afterStore;
    }

    /** Puts unused trade goods back in the input chest and finishes. */
    private void giveBack() {
        AbstractContainerMenu menu = access(input);
        if (menu == null) return;
        returnBorrowed(menu, InvUtil.parseItems(payItems.get()));
        containers.close();
        finish("the villagers are out of stock or want nothing more");
    }

    private void nextVillager() {
        containers.close();
        villagerIndex++;
        offerIndex = 0;
        usesBefore = -1;
        villagerSeen = false;
    }

    private void finish(String reason) {
        ChatUtil.info("Villager Trader finished after %d trade%s: %s.", trades, trades == 1 ? "" : "s", reason);
        setEnabled(false);
    }

    private void fail(String message, Object... args) {
        ChatUtil.error(message, args);
        setEnabled(false);
    }

    // ---- helpers -------------------------------------------------------------

    private AbstractContainerMenu access(BlockPos pos) {
        AbstractContainerMenu menu = containers.open(pos);
        if (menu == null && containers.error() != null) fail(containers.error());
        return menu;
    }

    /** Is this an offer we're allowed to make, ignoring whether we can pay right now? */
    private static boolean acceptable(MerchantOffer offer, Set<Item> pay, Set<Item> buy) {
        if (offer.isOutOfStock() || !pay.contains(offer.getCostA().getItem())) return false;
        if (!offer.getCostB().isEmpty() && !pay.contains(offer.getCostB().getItem())) return false;
        return buy.isEmpty() || buy.contains(offer.getResult().getItem());
    }

    /** Do we have the payment, counting items already sitting in the payment slots? */
    private static boolean affordable(MerchantMenu menu, MerchantOffer offer) {
        if (available(menu, offer.getItemCostA()) < offer.getCostA().getCount()) return false;
        Optional<ItemCost> b = offer.getItemCostB();
        return b.isEmpty() || available(menu, b.get()) >= offer.getCostB().getCount();
    }

    private static int available(MerchantMenu menu, ItemCost cost) {
        int n = 0;
        for (Slot slot : menu.slots) {
            boolean payment = slot.index < RESULT_SLOT;
            if ((payment || InvUtil.isPlayerSlot(slot)) && cost.test(slot.getItem())) n += slot.getItem().getCount();
        }
        return n;
    }

    /** Puts trade goods back into the open input chest until everything borrowed is returned. */
    private void returnBorrowed(AbstractContainerMenu menu, Set<Item> pay) {
        for (Slot slot : menu.slots) {
            if (borrowed <= 0) return;
            if (InvUtil.isPlayerSlot(slot) && pay.contains(slot.getItem().getItem())) moveBack(menu, slot, pay);
        }
    }

    private void moveBack(AbstractContainerMenu menu, Slot slot, Set<Item> pay) {
        int before = InvUtil.count(pay);
        InvUtil.quickMove(menu, slot);
        borrowed = Math.max(0, borrowed - (before - InvUtil.count(pay)));
    }

    /** The marked villagers, or every working adult villager in range; nearest first. */
    private List<Villager> findVillagers() {
        List<Villager> found = new ArrayList<>();
        double maxSq = range.get() * range.get();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof Villager v) || !v.isAlive()) continue;
            if (!marked.isEmpty()) {
                if (marked.contains(v.getUUID())) found.add(v);
                continue;
            }
            VillagerProfession job = v.getVillagerData().getProfession();
            if (v.isBaby() || job == VillagerProfession.NONE || job == VillagerProfession.NITWIT) continue;
            if (v.distanceToSqr(mc.player) <= maxSq) found.add(v);
        }
        if (!marked.isEmpty() && found.size() < marked.size()) {
            ChatUtil.info("%d marked villager%s not loaded nearby.", marked.size() - found.size(), marked.size() - found.size() == 1 ? " is" : "s are");
        }
        found.sort(Comparator.comparingDouble(v -> v.distanceToSqr(mc.player)));
        return found;
    }

    private static Pathfinder pathfinder() {
        return CometClient.get().modules().get(Pathfinder.class);
    }

    // ---- persistence ---------------------------------------------------------

    /** Loads the saved setup for the world the player is in, if that's not the one already loaded. */
    private void syncSetup() {
        String key = WorldStore.currentKey();
        if (Objects.equals(key, setupWorld)) return;
        setupWorld = key;
        input = output = null;
        marked.clear();
        JsonObject data = key == null ? null : CometClient.get().worlds().get(key, "trade");
        if (data == null) return;
        input = WorldStore.readPos(data.get("input"));
        output = WorldStore.readPos(data.get("output"));
        if (data.get("villagers") instanceof JsonArray array) {
            for (JsonElement e : array) {
                try {
                    marked.add(UUID.fromString(e.getAsString()));
                } catch (Exception ignored) {
                    // skip malformed entries
                }
            }
        }
    }

    private void saveSetup() {
        if (setupWorld == null) return;
        JsonObject data = null;
        if (input != null || output != null || !marked.isEmpty()) {
            data = new JsonObject();
            if (input != null) data.addProperty("input", WorldStore.writePos(input));
            if (output != null) data.addProperty("output", WorldStore.writePos(output));
            JsonArray array = new JsonArray();
            for (UUID id : marked) array.add(id.toString());
            data.add("villagers", array);
        }
        CometClient.get().worlds().put(setupWorld, "trade", data);
    }

    @Override
    public String getInfo() { return step == null ? null : String.valueOf(trades); }
}
