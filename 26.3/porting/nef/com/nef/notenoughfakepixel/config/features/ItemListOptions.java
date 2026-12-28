package com.nef.notenoughfakepixel.config.features;

import com.google.gson.annotations.Expose;
import com.nef.notenoughfakepixel.deps.moulconfig.annotations.*;
import com.nef.notenoughfakepixel.items.ItemBrowser;

public final class ItemListOptions {
    @Expose
    @ConfigOption(name = "Show Item List", desc = "Show the searchable SkyBlock item list beside your inventory. Click for recipes or right-click for uses.")
    @ConfigEditorBoolean
    public boolean enabled = true;

    @ConfigOption(name = "Recipe Viewer", desc = "Browse all items. You can also use /nef items or /nef recipe followed by an item name.")
    @ConfigEditorButton(buttonText = "Open")
    public transient Runnable open = () -> ItemBrowser.open("items", "");

    @Expose
    @ConfigOption(name = "Show in SkyBlock Chests", desc = "Also show the list beside regular SkyBlock chest menus.")
    @ConfigEditorBoolean
    public boolean chests = true;

    @Expose
    @ConfigOption(name = "Recipe Hotkeys", desc = "Hover an inventory item and press R for its recipes or U for its uses.")
    @ConfigEditorBoolean
    public boolean hotkeys = true;
}
