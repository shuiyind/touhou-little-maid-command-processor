package com.maidcommandprocessor.handler;

import com.maidcommandprocessor.handler.PermissionModule.PermissionLevel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionModuleTest {

    @Test
    void adminCanRevokeAnyGrantedLevel() {
        assertTrue(PermissionRules.canRevoke(PermissionLevel.ADMIN, PermissionLevel.BASIC));
        assertTrue(PermissionRules.canRevoke(PermissionLevel.ADMIN, PermissionLevel.ADVANCED));
        assertTrue(PermissionRules.canRevoke(PermissionLevel.ADMIN, PermissionLevel.ADMIN));
    }

    @Test
    void advancedCanOnlyRevokeBasic() {
        assertTrue(PermissionRules.canRevoke(PermissionLevel.ADVANCED, PermissionLevel.BASIC));
        assertFalse(PermissionRules.canRevoke(PermissionLevel.ADVANCED, PermissionLevel.ADVANCED));
        assertFalse(PermissionRules.canRevoke(PermissionLevel.ADVANCED, PermissionLevel.ADMIN));
    }

    @Test
    void basicAndNoneCannotRevokeAndNoneIsNotARevocationTarget() {
        assertFalse(PermissionRules.canRevoke(PermissionLevel.BASIC, PermissionLevel.BASIC));
        assertFalse(PermissionRules.canRevoke(PermissionLevel.NONE, PermissionLevel.BASIC));
        assertFalse(PermissionRules.canRevoke(PermissionLevel.ADMIN, PermissionLevel.NONE));
        assertFalse(PermissionRules.canRevoke(PermissionLevel.ADVANCED, PermissionLevel.NONE));
    }

    @Test
    void onlyAdminCanGrantOrSet() {
        assertTrue(PermissionRules.canGrant(PermissionLevel.ADMIN));
        assertTrue(PermissionRules.canSet(PermissionLevel.ADMIN));
        assertFalse(PermissionRules.canGrant(PermissionLevel.ADVANCED));
        assertFalse(PermissionRules.canSet(PermissionLevel.ADVANCED));
        assertFalse(PermissionRules.canGrant(PermissionLevel.BASIC));
    }

    @Test
    void implicitAdminOnlyAppliesWithoutAnExplicitRecord() {
        assertEquals(PermissionLevel.ADMIN, PermissionRules.effectiveLevel(null, false, true));
        assertEquals(PermissionLevel.ADMIN, PermissionRules.effectiveLevel(null, true, false));
        assertEquals(PermissionLevel.NONE, PermissionRules.effectiveLevel(null, false, false));
    }

    @Test
    void explicitRevocationToNoneWinsOverImplicitAdmin() {
        // revokePermission persists NONE instead of removing the record, so an
        // OP or singleplayer owner stays revoked instead of falling back to ADMIN.
        assertEquals(PermissionLevel.NONE, PermissionRules.effectiveLevel(PermissionLevel.NONE, true, true));
        assertEquals(PermissionLevel.BASIC, PermissionRules.effectiveLevel(PermissionLevel.BASIC, true, true));
    }
}
