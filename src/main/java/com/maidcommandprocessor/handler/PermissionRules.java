package com.maidcommandprocessor.handler;

import com.maidcommandprocessor.handler.PermissionModule.PermissionLevel;

/**
 * Pure permission-matrix rules. Kept outside {@link PermissionModule} so the
 * rules can be tested without Minecraft server classes on the runtime
 * classpath.
 */
public final class PermissionRules {

    private PermissionRules() {
    }

    public static boolean canGrant(PermissionLevel operatorLevel) {
        return operatorLevel == PermissionLevel.ADMIN;
    }

    public static boolean canSet(PermissionLevel operatorLevel) {
        return operatorLevel == PermissionLevel.ADMIN;
    }

    /**
     * Resolves the effective level. An explicit stored level (including NONE)
     * always wins; implicit ADMIN applies only to players without a record.
     */
    public static PermissionLevel effectiveLevel(
            PermissionLevel storedLevel,
            boolean singleplayerOwner,
            boolean vanillaOpLevelThreeOrHigher) {
        if (storedLevel != null) {
            return storedLevel;
        }
        if (singleplayerOwner || vanillaOpLevelThreeOrHigher) {
            return PermissionLevel.ADMIN;
        }
        return PermissionLevel.NONE;
    }

    /**
     * ADMIN can revoke any non-NONE level. ADVANCED can only revoke BASIC.
     */
    public static boolean canRevoke(PermissionLevel revokerLevel, PermissionLevel targetLevel) {
        if (targetLevel == PermissionLevel.NONE) {
            return false;
        }
        return revokerLevel == PermissionLevel.ADMIN
                || (revokerLevel == PermissionLevel.ADVANCED && targetLevel == PermissionLevel.BASIC);
    }
}
