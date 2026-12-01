package com.thedonmoose.farra.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UidIdentityTest {

    @Test
    fun shellUidIsPrivileged() {
        val identity = UidIdentity.fromUid(2000)
        assertEquals(UidIdentity.SHELL, identity)
        assertTrue(identity.isPrivilegedUid)
    }

    @Test
    fun rootUidIsPrivileged() {
        val identity = UidIdentity.fromUid(0)
        assertEquals(UidIdentity.ROOT, identity)
        assertTrue(identity.isPrivilegedUid)
    }

    @Test
    fun appUidIsNotPrivileged() {
        val identity = UidIdentity.fromUid(10248)
        assertEquals(UidIdentity.OTHER, identity)
        assertFalse(identity.isPrivilegedUid)
    }
}
