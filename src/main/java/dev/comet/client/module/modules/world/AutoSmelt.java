package dev.comet.client.module.modules.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.comet.client.CometClient;
import dev.comet.client.command.CommandManager;
import dev.comet.client.config.WorldStore;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.pathing.BlockScanner;
import dev.comet.client.pathing.Goal;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.setting.StringSetting;
import dev.comet.client.util.ChatUtil;
import dev.comet.client.util.ContainerAccess;
import dev.comet.client.util.InvUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Smelting errands: takes ores and fuel from an input chest, spreads them over the
 * furnaces, waits, collects the results and puts them in an output chest, repeating
 * until the input chest has nothing left to smelt. Walking is done by the
 * {@link Pathfinder} (which never breaks or places blocks on these trips). Chests and
 * furnaces are marked with the {@code .smelt} command and saved per world in the
 * {@link WorldStore}, so each server and dimension keeps its own setup.
 */
public class AutoSmelt extends Module {
    private enum Step { FETCH, LOAD, WAIT, COLLECT, STORE }

    private static final int FURNACE_TICKS = 200, BLAST_FURNACE_TICKS = 100;

    private final StringSetting inputs = string("Inputs", "Comma-separated item ids to take from the input chest and smelt.",
            "raw_iron,raw_gold,raw_copper,iron_ore,deepslate_iron_ore,gold_ore,deepslate_gold_ore,nether_gold_ore,"
                    + "copper_ore,deepslate_copper_ore,ancient_debris");
    private final StringSetting fuels = string("Fuels", "Comma-separated item ids that may be burned.", "coal,charcoal,coal_block");
    private final NumberSetting furnaceRange = number("Furnace Range", "How far to look for furnaces when none are marked.", 16, 4, 48, 1);

    private BlockPos input, output;
    private final List<BlockPos> marked = new ArrayList<>();
    /** World key the setup above belongs to, or null before one is loaded. */
    private String setupWorld;

    private List<BlockPos> furnaces;
    private Step step;
    private int furnaceIndex;
    private int waitTicks, longestCook;
    private final Set<Item> results = new HashSet<>();
    private int smelted, smeltedAtLastStore;
    private boolean inputEmpty, furnacesBusy, warnedFuel;
    private int idleRounds;
    /** Fuel items taken from the input chest that haven't been burned or returned yet. */
    private int fuelBorrowed;
    private final ContainerAccess containers = new ContainerAccess();

    public AutoSmelt() { super("Auto Smelt", "Smelts ores from a chest in nearby furnaces and stores the results.", Category.WORLD); }

    // ---- setup used by .smelt ------------------------------------------------

    public void setInput(BlockPos pos) {
        syncSetup();
        input = pos;
        saveSetup();
    }

    public void setOutput(BlockPos pos) {
        syncSetup();
        output = pos;
        saveSetup();
    }

    public BlockPos getInput() {
        syncSetup();
        return input;
    }

    public BlockPos getOutput() {
        syncSetup();
        return output;
    }

    public List<BlockPos> getFurnaces() {
        syncSetup();
        return List.copyOf(marked);
    }

    /** Adds or removes a furnace; returns true if it was added. */
    public boolean toggleFurnace(BlockPos pos) {
        syncSetup();
        boolean added = !marked.remove(pos);
        if (added) marked.add(pos);
        saveSetup();
        return added;
    }

    public void clear() {
        syncSetup();
        input = output = null;
        marked.clear();
        saveSetup();
    }

    // ---- persistence ---------------------------------------------------------

    /** Loads the saved setup for the world the player is in, if that's not the one already loaded. */
    private void syncSetup() {
        String key = WorldStore.currentKey();
        if (Objects.equals(key, setupWorld)) return;
        setupWorld = key;
        input = output = null;
        marked.clear();
        JsonObject data = key == null ? null : CometClient.get().worlds().get(key, "smelt");
        if (data == null) return;
        input = WorldStore.readPos(data.get("input"));
        output = WorldStore.readPos(data.get("output"));
        if (data.get("furnaces") instanceof JsonArray array) {
            for (JsonElement e : array) {
                BlockPos pos = WorldStore.readPos(e);
                if (pos != null) marked.add(pos);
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
            for (BlockPos pos : marked) array.add(WorldStore.writePos(pos));
            data.add("furnaces", array);
        }
        CometClient.get().worlds().put(setupWorld, "smelt", data);
    }

    // ---- lifecycle -----------------------------------------------------------

    @Override
    protected void onEnable() {
        furnaces = null;
        step = Step.FETCH;
        furnaceIndex = 0;
        results.clear();
        smelted = smeltedAtLastStore = 0;
        inputEmpty = furnacesBusy = warnedFuel = false;
        idleRounds = 0;
        fuelBorrowed = 0;
        containers.reset();
    }

    @Override
    protected void onDisable() {
        if (mc.player == null) return;
        Pathfinder pathfinder = pathfinder();
        if (pathfinder.isEnabled() && pathfinder.getGoal() instanceof Goal.Near) pathfinder.setEnabled(false);
        closeMenu();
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
            fail("Look at the chest with the ores and type %ssmelt input first.", CommandManager.getPrefix());
            return;
        }
        if (furnaces == null) {
            furnaces = marked.isEmpty() ? nearbyFurnaces() : List.copyOf(marked);
            if (furnaces.isEmpty()) {
                fail("No furnaces within %d blocks. Mark some with %ssmelt furnace.", furnaceRange.getInt(), CommandManager.getPrefix());
                return;
            }
        }
        if (pathfinder().isEnabled()) return; // walking somewhere

        switch (step) {
            case FETCH -> fetch();
            case LOAD -> load();
            case WAIT -> {
                if (--waitTicks <= 0) begin(Step.COLLECT);
            }
            case COLLECT -> collect();
            case STORE -> store();
        }
    }

    // ---- steps ---------------------------------------------------------------

    /** Takes as many inputs as the furnaces hold, plus fuel to burn them. */
    private void fetch() {
        AbstractContainerMenu menu = access(input);
        if (menu == null) return;
        Set<Item> in = InvUtil.parseItems(inputs.get()), fuel = InvUtil.parseItems(fuels.get());
        int capacity = furnaces.size() * 64;
        for (Slot slot : menu.slots) {
            if (InvUtil.isPlayerSlot(slot) || !in.contains(slot.getItem().getItem())) continue;
            if (InvUtil.count(in) >= capacity || InvUtil.freeSlots() <= 1) break; // keep a slot free for results
            InvUtil.quickMove(menu, slot);
        }
        int burnNeeded = InvUtil.count(in) * FURNACE_TICKS;
        for (Slot slot : menu.slots) {
            if (InvUtil.isPlayerSlot(slot) || !fuel.contains(slot.getItem().getItem())) continue;
            if (burnTime(fuel) >= burnNeeded || InvUtil.freeSlots() == 0) break;
            int before = InvUtil.count(fuel);
            InvUtil.quickMove(menu, slot);
            fuelBorrowed += InvUtil.count(fuel) - before;
        }
        inputEmpty = true;
        for (Slot slot : menu.slots) {
            if (!InvUtil.isPlayerSlot(slot) && in.contains(slot.getItem().getItem())) inputEmpty = false;
        }
        boolean done = InvUtil.count(in) == 0 && inputEmpty && !furnacesBusy;
        if (done) {
            // Put back the fuel we took but didn't need.
            for (Slot slot : menu.slots) {
                if (fuelBorrowed <= 0) break;
                if (!InvUtil.isPlayerSlot(slot) || !fuel.contains(slot.getItem().getItem())) continue;
                int before = InvUtil.count(fuel);
                InvUtil.quickMove(menu, slot);
                fuelBorrowed -= before - InvUtil.count(fuel);
            }
        }
        closeMenu();

        if (done) {
            finish();
        } else if (InvUtil.count(in) > 0) {
            begin(Step.LOAD);
        } else if (furnacesBusy) {
            waitTicks = FURNACE_TICKS;
            step = Step.WAIT;
        } else {
            fail("Your inventory is full.");
        }
    }

    /** Fills each furnace with a share of the inputs and just enough fuel. */
    private void load() {
        if (furnaceIndex >= furnaces.size()) {
            waitTicks = longestCook + 20;
            step = Step.WAIT;
            return;
        }
        if (furnaceIndex == 0) longestCook = 0;
        BlockPos pos = furnaces.get(furnaceIndex);
        if (!(access(pos) instanceof AbstractFurnaceMenu menu)) return;
        takeResult(menu);

        Set<Item> in = InvUtil.parseItems(inputs.get()), fuel = InvUtil.parseItems(fuels.get());
        int furnacesLeft = furnaces.size() - furnaceIndex;
        int share = (InvUtil.count(in) + furnacesLeft - 1) / furnacesLeft;
        Slot ingredient = menu.getSlot(AbstractFurnaceMenu.INGREDIENT_SLOT);
        for (Slot slot : menu.slots) {
            if (ingredient.getItem().getCount() >= share) break;
            ItemStack stack = slot.getItem();
            if (!InvUtil.isPlayerSlot(slot) || !in.contains(stack.getItem())) continue;
            if (!ingredient.getItem().isEmpty() && !ItemStack.isSameItemSameComponents(stack, ingredient.getItem())) continue;
            InvUtil.quickMove(menu, slot);
        }

        int cookTicks = mc.level.getBlockState(pos).is(Blocks.BLAST_FURNACE) ? BLAST_FURNACE_TICKS : FURNACE_TICKS;
        int burnNeeded = ingredient.getItem().getCount() * cookTicks - burnTime(menu.getSlot(AbstractFurnaceMenu.FUEL_SLOT).getItem());
        if (burnNeeded > 0) addFuel(menu, fuel, burnNeeded);
        longestCook = Math.max(longestCook, ingredient.getItem().getCount() * cookTicks);
        closeMenu();
        furnaceIndex++;
    }

    /** Takes finished items out of every furnace. */
    private void collect() {
        if (furnaceIndex == 0) furnacesBusy = false;
        if (furnaceIndex >= furnaces.size()) {
            step = Step.STORE;
            return;
        }
        if (!(access(furnaces.get(furnaceIndex)) instanceof AbstractFurnaceMenu menu)) return;
        takeResult(menu);
        if (!menu.getSlot(AbstractFurnaceMenu.INGREDIENT_SLOT).getItem().isEmpty()) furnacesBusy = true;
        closeMenu();
        furnaceIndex++;
    }

    /** Puts the smelted items in the output chest and decides what to do next. */
    private void store() {
        AbstractContainerMenu menu = access(output != null ? output : input);
        if (menu == null) return;
        for (Slot slot : menu.slots) {
            if (InvUtil.isPlayerSlot(slot) && results.contains(slot.getItem().getItem())) InvUtil.quickMove(menu, slot);
        }
        boolean full = false;
        for (Slot slot : menu.slots) {
            if (InvUtil.isPlayerSlot(slot) && results.contains(slot.getItem().getItem())) full = true;
        }
        closeMenu();
        if (full) {
            fail("The output chest is full.");
            return;
        }

        // Furnaces that keep their items without producing anything have run out of fuel.
        idleRounds = smelted == smeltedAtLastStore ? idleRounds + 1 : 0;
        smeltedAtLastStore = smelted;
        if (idleRounds >= 2) {
            fail("The furnaces stopped smelting; they are probably out of fuel.");
            return;
        }
        boolean moreToFetch = !inputEmpty || InvUtil.count(InvUtil.parseItems(inputs.get())) > 0;
        if (!moreToFetch && furnacesBusy) {
            waitTicks = FURNACE_TICKS;
            step = Step.WAIT;
        } else {
            begin(Step.FETCH); // fetches more, or returns spare fuel and finishes
        }
    }

    private void begin(Step next) {
        step = next;
        furnaceIndex = 0;
    }

    private void finish() {
        ChatUtil.info("Auto Smelt finished: smelted %d items.", smelted);
        setEnabled(false);
    }

    private void fail(String message, Object... args) {
        ChatUtil.error(message, args);
        setEnabled(false);
    }

    // ---- containers ----------------------------------------------------------

    /** Opens the container at {@code pos} (walking there first); null until it's ready. Stops on failure. */
    private AbstractContainerMenu access(BlockPos pos) {
        AbstractContainerMenu menu = containers.open(pos);
        if (menu == null && containers.error() != null) fail(containers.error());
        return menu;
    }

    private void closeMenu() {
        containers.close();
    }

    private void takeResult(AbstractContainerMenu menu) {
        Slot result = menu.getSlot(AbstractFurnaceMenu.RESULT_SLOT);
        ItemStack stack = result.getItem();
        if (stack.isEmpty()) return;
        int before = stack.getCount();
        results.add(stack.getItem());
        InvUtil.quickMove(menu, result);
        smelted += before - result.getItem().getCount();
    }

    /** Moves exactly enough fuel into the fuel slot to supply {@code burnNeeded} ticks. */
    private void addFuel(AbstractContainerMenu menu, Set<Item> fuel, int burnNeeded) {
        Slot target = menu.getSlot(AbstractFurnaceMenu.FUEL_SLOT);
        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            if (burnNeeded <= 0) return;
            if (!InvUtil.isPlayerSlot(slot) || !fuel.contains(stack.getItem())) continue;
            ItemStack current = target.getItem();
            if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(stack, current)) continue;
            int perItem = stack.getBurnTime(RecipeType.SMELTING);
            int space = stack.getMaxStackSize() - current.getCount();
            int amount = Math.min(Math.min((burnNeeded + perItem - 1) / perItem, stack.getCount()), space);
            if (amount <= 0) continue;
            // Carry the stack, drop one item at a time with right clicks, then put the rest back.
            InvUtil.click(menu, slot.index, 0, ClickType.PICKUP);
            for (int i = 0; i < amount; i++) InvUtil.click(menu, target.index, 1, ClickType.PICKUP);
            InvUtil.click(menu, slot.index, 0, ClickType.PICKUP);
            burnNeeded -= amount * perItem;
            fuelBorrowed = Math.max(0, fuelBorrowed - amount);
        }
        if (burnNeeded > 0 && !warnedFuel) {
            ChatUtil.error("Not enough fuel to smelt everything; put more in the input chest.");
            warnedFuel = true;
        }
    }

    // ---- helpers -------------------------------------------------------------

    /** Total burn time, in ticks, of the given fuels in the player's inventory. */
    private static int burnTime(Set<Item> fuel) {
        var inv = mc.player.getInventory();
        int ticks = 0;
        for (int i = 0; i < 36; i++) if (fuel.contains(inv.getItem(i).getItem())) ticks += burnTime(inv.getItem(i));
        return ticks;
    }

    private static int burnTime(ItemStack stack) {
        return stack.isEmpty() ? 0 : stack.getBurnTime(RecipeType.SMELTING) * stack.getCount();
    }

    private List<BlockPos> nearbyFurnaces() {
        int range = furnaceRange.getInt();
        BlockPos center = mc.player.blockPosition();
        List<BlockPos> found = BlockScanner.find(mc.level, Set.of(Blocks.FURNACE, Blocks.BLAST_FURNACE), center, range / 16 + 1, 64);
        found.removeIf(p -> p.distSqr(center) > range * range || !(mc.level.getBlockEntity(p) instanceof AbstractFurnaceBlockEntity));
        return found;
    }

    private static Pathfinder pathfinder() {
        return CometClient.get().modules().get(Pathfinder.class);
    }

    @Override
    public String getInfo() {
        return step == null ? null : step.name().charAt(0) + step.name().substring(1).toLowerCase() + " " + smelted;
    }
}
