package com.shatterpointstudio.haywire.world;

import com.shatterpointstudio.haywire.game.AnimalType;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.inventory.ActiveSlotInventoryComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

// SetupItems — the physical setup pieces Alayna places herself.
// ==============================================================
// BEGINNER NOTE — what is this file?
// Alayna asked (2026-12-11) for commands that spawn the pen
// gate and the task-station signs so she can type the
// command and then place them where they belong:
//
//   /haywirepen gate   — a hardwood gate for the coop
//   /haywiretask sign  — an under-construction sign
//
// Each is a Haywire item that inherits (Parent) the vanilla
// item, so it looks EXACTLY like the current in-game piece:
//   Haywire_PenGate  <- Wood_Hardwood_Fence_Gate
//   Haywire_TaskSign <- Furniture_Construction_Sign
// (both ids verified in extracted game-file catalogs; the
// sign's translation key still says InConstruction, but its
// item id is Furniture_Construction_Sign in two catalogs).
// The Haywire copies only add the hover prompt + Use
// interaction (see the item JSONs). Placing one registers
// the pen / station — see SetupPlacementSystem.
//
// ONLY the Haywire copies count as setup pieces (Alayna,
// 2026-12-12): placing a regular hardwood gate or a regular
// construction sign is ordinary building and must never set
// the pen / register a station or send a Haywire message.
// The old vanilla-id fallback did exactly that. If a Haywire
// copy ever fails to load, giving fails loudly instead of
// handing out a vanilla piece that cannot register.
public final class SetupItems {

    public static final String PEN_GATE_ITEM = "Haywire_PenGate";
    public static final String PEN_GATE_VANILLA = "Wood_Hardwood_Fence_Gate";
    // Legacy single sign id, kept so already-placed signs load
    // and can be migrated to their slot variant at scramble.
    public static final String TASK_SIGN_ITEM = "Haywire_TaskSign";
    public static final String TASK_SIGN_VANILLA = "Furniture_Construction_Sign";
    public static final String EXIT_GATE_VANILLA = "Furniture_Human_Ruins_Door_Large";
    public static String exitGateItemForSlot(int slot) { return "Haywire_ExitGate" + slot; }
    public static int exitGateSlot(String itemId) {
        if ("Haywire_ExitGate1".equals(itemId)) return 1;
        if ("Haywire_ExitGate2".equals(itemId)) return 2;
        return -1;
    }
    public static boolean isExitGate(String itemId) { return exitGateSlot(itemId) > 0; }

    // Per-station sign variants (Alayna, 2026-12-12): one block
    // type per station slot, so the vanilla crosshair prompt
    // belongs to THAT sign and can never flip to a neighbouring
    // station's name while rotating around an inactive sign.
    public static String taskSignItemForSlot(int slot) {
        return slot >= 1 && slot <= 6 ? TASK_SIGN_ITEM + slot : TASK_SIGN_ITEM;
    }

    // Which slot a sign item/block id belongs to, or -1 for the
    // legacy sign / anything else.
    public static int taskSignSlot(String itemId) {
        if (itemId != null && itemId.startsWith(TASK_SIGN_ITEM)
                && itemId.length() == TASK_SIGN_ITEM.length() + 1) {
            char digit = itemId.charAt(itemId.length() - 1);
            if (digit >= '1' && digit <= '6') {
                return digit - '0';
            }
        }
        return -1;
    }

    public static boolean isTaskSignVariant(String itemId) {
        return taskSignSlot(itemId) > 0;
    }

    private SetupItems() {
    }

    // Exact Haywire ids only — never the vanilla parents.
    // Per-type pen gates (2026-12-24): Haywire_PenGate is the
    // chicken coop gate (existing placed gates keep working),
    // Haywire_PenGate_Pig/Cow/Sheep/Goat register their own pens.
    public static boolean isPenGate(String itemId) {
        return penGateAnimalType(itemId) != null;
    }

    public static AnimalType penGateAnimalType(String itemId) {
        return AnimalType.byPenGateItemId(itemId);
    }

    public static String penGateItemFor(AnimalType type) {
        return type == null ? PEN_GATE_ITEM : type.penGateItemId();
    }

    public static boolean isTaskSign(String itemId) {
        return TASK_SIGN_ITEM.equals(itemId) || isTaskSignVariant(itemId);
    }

    // Give one setup item into the first free hotbar slot and
    // put it in hand. Returns the item id given, or null when
    // the Haywire copy does not exist or the hotbar is full.
    // Never falls back to the vanilla parent: a regular gate /
    // sign does not register setup (see above), so handing one
    // out would silently break the setup flow. The vanilla id
    // parameter is kept only so callers name the parent they
    // copied; it is never given. Never overwrites held items.
    public static String give(Ref<EntityStore> ref, Store<EntityStore> store,
                              String haywireItemId, String vanillaItemId) {
        String itemId = itemExists(haywireItemId) ? haywireItemId : null;
        if (itemId == null || ref == null || !ref.isValid()) {
            return null;
        }
        ActiveSlotInventoryComponent hotbar =
                store.getComponent(ref, InventoryComponent.Hotbar.getComponentType());
        ItemContainer slots = hotbar == null ? null : hotbar.getInventory();
        if (slots == null) {
            return null;
        }
        for (short slot = 0; slot < slots.getCapacity(); slot++) {
            ItemStack held = slots.getItemStack(slot);
            if (held != null && !held.isEmpty() && itemId.equals(held.getItemId())) {
                hotbar.setActiveSlot((byte) slot, ref, store);
                return itemId;
            }
        }
        for (short slot = 0; slot < slots.getCapacity(); slot++) {
            ItemStack held = slots.getItemStack(slot);
            if ((held == null || held.isEmpty())
                    && slots.setItemStackForSlot(slot, new ItemStack(itemId, 1)).succeeded()) {
                hotbar.setActiveSlot((byte) slot, ref, store);
                return itemId;
            }
        }
        return null;
    }

    private static boolean itemExists(String itemId) {
        try {
            return Item.getAssetMap().getAsset(itemId) != null;
        } catch (RuntimeException error) {
            return false;
        }
    }
}
