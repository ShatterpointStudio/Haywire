package com.shatterpointstudio.haywire.world;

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
// If a Haywire copy ever fails to load (a renamed vanilla
// parent in a future update), giving falls back to the
// vanilla item itself, and placement detection accepts
// either id — setup still works, just without the prompt.
public final class SetupItems {

    public static final String PEN_GATE_ITEM = "Haywire_PenGate";
    public static final String PEN_GATE_VANILLA = "Wood_Hardwood_Fence_Gate";
    public static final String TASK_SIGN_ITEM = "Haywire_TaskSign";
    public static final String TASK_SIGN_VANILLA = "Furniture_Construction_Sign";

    private SetupItems() {
    }

    public static boolean isPenGate(String itemId) {
        return PEN_GATE_ITEM.equals(itemId) || PEN_GATE_VANILLA.equals(itemId);
    }

    public static boolean isTaskSign(String itemId) {
        return TASK_SIGN_ITEM.equals(itemId) || TASK_SIGN_VANILLA.equals(itemId);
    }

    // Give one setup item into the first free hotbar slot and
    // put it in hand. Returns the item id given, or null when
    // neither the Haywire copy nor the vanilla item exists,
    // or the hotbar is full. Never overwrites anything held.
    public static String give(Ref<EntityStore> ref, Store<EntityStore> store,
                              String haywireItemId, String vanillaItemId) {
        String itemId = itemExists(haywireItemId) ? haywireItemId
                : itemExists(vanillaItemId) ? vanillaItemId : null;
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
