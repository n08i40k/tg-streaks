package ru.n08i40k.shim.pills;

import com.exteragram.messenger.pillstack.core.PillStackConfig;

import java.util.List;

final class PillStackConfigBridge {
    private PillStackConfigBridge() {
    }

    static List<Integer> getActivePills() {
        return PillStackConfig.getActivePills();
    }

    static List<Integer> getHiddenPills() {
        return PillStackConfig.getHiddenPills();
    }

    static void savePillsLayout() {
        PillStackConfig.savePillsLayout();
    }
}
