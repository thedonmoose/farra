package com.thedonmoose.farra.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UidIdentityTest {

    @Test
    fun shellUidHasUhidPrivilege() {
        val identity = UidIdentity.fromUid(2000)
        assertEquals(UidIdentity.SHELL, identity)
        assertTrue(identity.hasUhidPrivilege)
    }

    @Test
    fun rootUidHasUhidPrivilege() {
        val identity = UidIdentity.fromUid(0)
        assertEquals(UidIdentity.ROOT, identity)
        assertTrue(identity.hasUhidPrivilege)
    }

    @Test
    fun appUidLacksUhidPrivilege() {
        val identity = UidIdentity.fromUid(10248)
        assertEquals(UidIdentity.OTHER, identity)
        assertFalse(identity.hasUhidPrivilege)
    }
}
