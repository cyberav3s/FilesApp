package com.cyberav3s.core.security

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class VaultManagerTest {
    private val dir: File = Files.createTempDirectory("vault").toFile()
    private var now = 1_000_000L
    private val wrapper = SoftwareKeyWrapper()
    private val bio = SoftwareBiometricKeys()

    private fun manager() = VaultManager(dir, wrapper, clock = { now }, iterations = 1_000, io = Dispatchers.Unconfined, biometricKeys = bio)

    @Test fun setupUnlocksAndLockForgetsKey() = runBlocking {
        val vm = manager()
        assertEquals(VaultState.NotSetUp, vm.state.value)
        vm.setUp("1234".toCharArray())
        assertEquals(VaultState.Unlocked, vm.state.value)
        vm.lock()
        assertFalse(vm.isUnlocked)
        assertTrue(vm.state.value is VaultState.Locked)
        try { vm.withKey { }; fail("expected locked") } catch (_: VaultLockedException) {}
    }

    @Test fun keySurvivesRestartAndIsStable() = runBlocking {
        val first = manager()
        first.setUp("4321".toCharArray())
        val k1 = first.withKey { it.encoded.copyOf() }
        val second = manager()
        assertTrue(second.state.value is VaultState.Locked)
        assertEquals(UnlockResult.Success, second.unlock("4321".toCharArray()))
        val k2 = second.withKey { it.encoded.copyOf() }
        assertTrue(k1.contentEquals(k2))
    }

    @Test fun wrongPinsCountDownThenLockOut() = runBlocking {
        val vm = manager().apply { setUp("0000".toCharArray()); lock() }
        assertEquals(UnlockResult.WrongPin(4), vm.unlock("1111".toCharArray()))
        assertEquals(UnlockResult.WrongPin(3), vm.unlock("2222".toCharArray()))
        vm.unlock("3333".toCharArray()); vm.unlock("4444".toCharArray())
        val out = vm.unlock("5555".toCharArray())
        assertTrue(out is UnlockResult.LockedOut)
        assertEquals(now + 30_000, (out as UnlockResult.LockedOut).untilMillis)
        assertTrue(manager().unlock("0000".toCharArray()) is UnlockResult.LockedOut)
        now += 30_001
        assertEquals(UnlockResult.Success, manager().unlock("0000".toCharArray()))
    }

    @Test fun lockoutDoublesEachRound() {
        assertEquals(30_000L, VaultManager.lockoutDuration(1))
        assertEquals(60_000L, VaultManager.lockoutDuration(2))
        assertEquals(3_600_000L, VaultManager.lockoutDuration(20))
    }

    @Test fun changePinKeepsTheSameKey() = runBlocking {
        val vm = manager()
        vm.setUp("1111".toCharArray())
        val before = vm.withKey { it.encoded.copyOf() }
        assertEquals(UnlockResult.Success, vm.changePin("1111".toCharArray(), "2222".toCharArray()))
        vm.lock()
        assertEquals(UnlockResult.WrongPin(4), vm.unlock("1111".toCharArray()))
        assertEquals(UnlockResult.Success, vm.unlock("2222".toCharArray()))
        assertTrue(before.contentEquals(vm.withKey { it.encoded.copyOf() }))
    }

    @Test fun lockWaitsForActiveUsers() = runBlocking {
        val vm = manager()
        vm.setUp("1234".toCharArray())
        vm.withKey {
            vm.lock()
            assertTrue("still unlocked while an import holds the key", vm.isUnlocked)
        }
        assertFalse(vm.isUnlocked)
    }

    @Test fun lostDeviceKeyIsReported() = runBlocking {
        val vm = manager()
        vm.setUp("1234".toCharArray()); vm.lock()
        wrapper.destroy()
        assertEquals(UnlockResult.KeyLost, vm.unlock("1234".toCharArray()))
    }

    @Test fun resetReturnsToFirstUse() = runBlocking {
        val vm = manager()
        vm.setUp("1234".toCharArray())
        var notified = false
        vm.addLockListener { notified = true }
        vm.reset()
        assertEquals(VaultState.NotSetUp, vm.state.value)
        assertTrue(notified)
        assertEquals(VaultState.NotSetUp, manager().state.value)
    }

    @Test fun fingerprintSlotUnlocksWithSameKeyAndSurvivesPinChange() = runBlocking {
        val vm = manager()
        vm.setUp("1234".toCharArray())
        val original = vm.withKey { it.encoded.copyOf() }
        vm.completeBiometricEnrollment(vm.beginBiometricEnrollment()!!)
        assertTrue(vm.biometricEnabled.value)
        vm.changePin("1234".toCharArray(), "9999".toCharArray())
        vm.lock()

        val fresh = manager()
        assertTrue(fresh.biometricEnabled.value)
        val cipher = fresh.beginBiometricUnlock().getOrThrow()!!
        assertEquals(UnlockResult.Success, fresh.unlockWithBiometric(cipher))
        assertTrue(original.contentEquals(fresh.withKey { it.encoded.copyOf() }))
    }

    @Test fun fingerprintUnlockClearsWrongPinCount() = runBlocking {
        val vm = manager()
        vm.setUp("1234".toCharArray())
        vm.completeBiometricEnrollment(vm.beginBiometricEnrollment()!!)
        vm.lock()
        vm.unlock("0000".toCharArray()); vm.unlock("0001".toCharArray())
        assertEquals(UnlockResult.Success, vm.unlockWithBiometric(vm.beginBiometricUnlock().getOrThrow()!!))
        vm.lock()
        assertEquals(UnlockResult.WrongPin(4), vm.unlock("0002".toCharArray()))
    }

    @Test fun newFingerprintEnrollmentDisablesTheSlot() = runBlocking {
        val vm = manager()
        vm.setUp("1234".toCharArray())
        vm.completeBiometricEnrollment(vm.beginBiometricEnrollment()!!)
        vm.lock()
        bio.invalidate()
        assertTrue(vm.beginBiometricUnlock().isFailure)
        assertFalse(vm.biometricEnabled.value)
        assertEquals(null, vm.beginBiometricUnlock().getOrThrow())
        assertEquals(UnlockResult.Success, vm.unlock("1234".toCharArray()))
    }

    @Test fun disableRemovesSlot() = runBlocking {
        val vm = manager()
        vm.setUp("1234".toCharArray())
        vm.completeBiometricEnrollment(vm.beginBiometricEnrollment()!!)
        vm.disableBiometric()
        assertFalse(vm.biometricEnabled.value)
        vm.lock()
        assertEquals(null, vm.beginBiometricUnlock().getOrThrow())
    }
}
