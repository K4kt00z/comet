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
import dev.comet.client.util.InvUtil;
import dev.comet.client.util.PlayerUtil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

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
    /** Ticks to wait for a container to open before clicking it again. */
    private static final int OPEN_TIMEOUT = 40;
    /** Ticks after a container opens before its contents are trusted (they arrive in a separate packet). */
    private static final int SYNC_TICKS = 5;
    private static final double REACH = 4.0;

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
    private BlockPos openPos;
    private int openTicks, travelAttempts;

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
        input = readPos(data.get("input"));
        output = readPos(data.get("output"));
        if (data.get("furnaces") instanceof JsonArray array) {
            for (JsonElement e : array) {
                BlockPos pos = readPos(e);
                if (pos != null) marked.add(pos);
            }
        }
    }

    private void saveSetup() {
        if (setupWorld == null) return;
        JsonObject data = null;
        if (input != null || output != null || !marked.isEmpty()) {
            data = new JsonObject();
            if (input != null) data.addProperty("input", writePos(input));
            if (output != null) data.addProperty("output", writePos(output));
            JsonArray array = new JsonArray();
            for (BlockPos pos : marked) array.add(writePos(pos));
            data.add("furnaces", array);
        }
        CometClient.get().worlds().put(setupWorld, "smelt", data);
    }

    private static String writePos(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private static BlockPos readPos(JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) return null;
        String[] parts = e.getAsString().trim().split("\\s+");
        if (parts.length != 3) return null;
        try {
            return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException ex) {
            return null;
        }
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
        openPos = null;
        travelAttempts = 0;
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
            if (isPlayerSlot(slot) || !in.contains(slot.getItem().getItem())) continue;
            if (count(in) >= capacity || freeSlots() <= 1) break; // keep a slot free for results
            quickMove(menu, slot);
        }
        int burnNeeded = count(in) * FURNACE_TICKS;
        for (Slot slot : menu.slots) {
            if (isPlayerSlot(slot) || !fuel.contains(slot.getItem().getItem())) continue;
            if (burnTime(fuel) >= burnNeeded || freeSlots() == 0) break;
            int before = count(fuel);
            quickMove(menu, slot);
            fuelBorrowed += count(fuel) - before;
        }
        inputEmpty = true;
        for (Slot slot : menu.slots) {
            if (!isPlayerSlot(slot) && in.contains(slot.getItem().getItem())) inputEmpty = false;
        }
        boolean done = count(in) == 0 && inputEmpty && !furnacesBusy;
        if (done) {
            // Put back the fuel we took but didn't need.
            for (Slot slot : menu.slots) {
                if (fuelBorrowed <= 0) break;
                if (!isPlayerSlot(slot) || !fuel.contains(slot.getItem().getItem())) continue;
                int before = count(fuel);
                quickMove(menu, slot);
                fuelBorrowed -= before - count(fuel);
            }
        }
        closeMenu();

        if (done) {
            finish();
        } else if (count(in) > 0) {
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
        int share = (count(in) + furnacesLeft - 1) / furnacesLeft;
        Slot ingredient = menu.getSlot(AbstractFurnaceMenu.INGREDIENT_SLOT);
        for (Slot slot : menu.slots) {
            if (ingredient.getItem().getCount() >= share) break;
            ItemStack stack = slot.getItem();
            if (!isPlayerSlot(slot) || !in.contains(stack.getItem())) continue;
            if (!ingredient.getItem().isEmpty() && !ItemStack.isSameItemSameComponents(stack, ingredient.getItem())) continue;
            quickMove(menu, slot);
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
            if (isPlayerSlot(slot) && results.contains(slot.getItem().getItem())) quickMove(menu, slot);
        }
        boolean full = false;
        for (Slot slot : menu.slots) {
            if (isPlayerSlot(slot) && results.contains(slot.getItem().getItem())) full = true;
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
        boolean moreToFetch = !inputEmpty || count(InvUtil.parseItems(inputs.get())) > 0;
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

    /**
     * Walks to and opens the container at {@code pos}. Call every tick; returns the menu
     * once it's open and its contents have arrived, null until then.
     */
    private AbstractContainerMenu access(BlockPos pos) {
        LocalPlayer p = mc.player;
        if (pos.equals(openPos)) {
            if (p.containerMenu != p.inventoryMenu) return ++openTicks > SYNC_TICKS ? p.containerMenu : null;
            if (++openTicks > OPEN_TIMEOUT) openPos = null; // didn't open, click again
            return null;
        }
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();
        if (!(mc.level.getBlockEntity(pos) instanceof Container)) {
            fail("The container at %s is gone.", pos.toShortString());
            return null;
        }

        Vec3 center = Vec3.atCenterOf(pos);
        if (p.getEyePosition().distanceTo(center) > REACH) {
            if (++travelAttempts > 3) fail("Can't reach %s.", pos.toShortString());
            else pathfinder().travel(new Goal.Near(pos, 2));
            return null;
        }
        travelAttempts = 0;

        float[] rot = PlayerUtil.rotationsTo(center);
        p.setYRot(rot[0]);
        p.setXRot(rot[1]);
        Vec3 toEyes = p.getEyePosition().subtract(center);
        Direction face = Direction.getNearest(toEyes.x, toEyes.y, toEyes.z);
        Vec3 hit = center.add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
        mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, pos, false));
        p.swing(InteractionHand.MAIN_HAND);
        openPos = pos;
        openTicks = 0;
        return null;
    }

    private void closeMenu() {
        if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        openPos = null;
    }

    private void takeResult(AbstractContainerMenu menu) {
        Slot result = menu.getSlot(AbstractFurnaceMenu.RESULT_SLOT);
        ItemStack stack = result.getItem();
        if (stack.isEmpty()) return;
        int before = stack.getCount();
        results.add(stack.getItem());
        quickMove(menu, result);
        smelted += before - result.getItem().getCount();
    }

    /** Moves exactly enough fuel into the fuel slot to supply {@code burnNeeded} ticks. */
    private void addFuel(AbstractContainerMenu menu, Set<Item> fuel, int burnNeeded) {
        Slot target = menu.getSlot(AbstractFurnaceMenu.FUEL_SLOT);
        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            if (burnNeeded <= 0) return;
            if (!isPlayerSlot(slot) || !fuel.contains(stack.getItem())) continue;
            ItemStack current = target.getItem();
            if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(stack, current)) continue;
            int perItem = stack.getBurnTime(RecipeType.SMELTING);
            int space = stack.getMaxStackSize() - current.getCount();
            int amount = Math.min(Math.min((burnNeeded + perItem - 1) / perItem, stack.getCount()), space);
            if (amount <= 0) continue;
            // Carry the stack, drop one item at a time with right clicks, then put the rest back.
            click(menu, slot.index, 0, ClickType.PICKUP);
            for (int i = 0; i < amount; i++) click(menu, target.index, 1, ClickType.PICKUP);
            click(menu, slot.index, 0, ClickType.PICKUP);
            burnNeeded -= amount * perItem;
            fuelBorrowed = Math.max(0, fuelBorrowed - amount);
        }
        if (burnNeeded > 0 && !warnedFuel) {
            ChatUtil.error("Not enough fuel to smelt everything; put more in the input chest.");
            warnedFuel = true;
        }
    }

    private static void quickMove(AbstractContainerMenu menu, Slot slot) {
        click(menu, slot.index, 0, ClickType.QUICK_MOVE);
    }

    private static void click(AbstractContainerMenu menu, int slot, int button, ClickType type) {
        mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, mc.player);
    }

    // ---- helpers -------------------------------------------------------------

    private static boolean isPlayerSlot(Slot slot) {
        return slot.container == mc.player.getInventory();
    }

    private static int count(Set<Item> items) {
        var inv = mc.player.getInventory();
        int n = 0;
        for (int i = 0; i < 36; i++) if (items.contains(inv.getItem(i).getItem())) n += inv.getItem(i).getCount();
        return n;
    }

    private static int freeSlots() {
        var inv = mc.player.getInventory();
        int n = 0;
        for (int i = 0; i < 36; i++) if (inv.getItem(i).isEmpty()) n++;
        return n;
    }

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
