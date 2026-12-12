package com.power.powercables.filter;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

/** Tooltip image data of a filter item: its ghost items (drawn as icons) and its mode. */
public record FilterTooltip(FilterData data, int slots) implements TooltipComponent {}
