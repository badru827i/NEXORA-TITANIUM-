package com.nexora.titanium.auth

import android.content.Context
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AuthRepositoryTest {
    private lateinit var context: Context
    private lateinit var repository: AuthRepository

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("nexora_google_profiles", Context.MODE_PRIVATE).edit().clear().commit()
        repository = AuthRepository(context)
    }

    @Test fun storesAtMostFiveProfilesAndRejectsSixth() {
        for (index in 1..5) {
            assertTrue(repository.saveProfile(UserSession("User $index", "user$index@example.com", "transient-token")))
        }
        assertFalse(repository.saveProfile(UserSession("User 6", "user6@example.com", "transient-token")))
        assertEquals(5, repository.getProfiles().size)
    }

    @Test fun duplicateEmailUpdatesProfileInsteadOfConsumingSlot() {
        assertTrue(repository.saveProfile(UserSession("Old Name", "Person@Example.com", "token")))
        assertTrue(repository.saveProfile(UserSession("New Name", "person@example.com", "token")))
        assertEquals(1, repository.getProfiles().size)
        assertEquals("New Name", repository.getDisplayName())
    }

    @Test fun switchingAndRemovingProfilesKeepsActiveSelectionValid() {
        repository.saveProfile(UserSession("One", "one@example.com", "token"))
        repository.saveProfile(UserSession("Two", "two@example.com", "token"))
        assertTrue(repository.setActiveAccount("one@example.com"))
        repository.removeProfile("one@example.com")
        assertNotEquals("one@example.com", repository.getActiveEmail())
        assertEquals(1, repository.getProfiles().size)
    }
}
