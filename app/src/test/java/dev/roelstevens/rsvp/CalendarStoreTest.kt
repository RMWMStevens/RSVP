package dev.roelstevens.rsvp

import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarStoreTest {

    private fun row(
        id: Long,
        account: String,
        owner: String,
        synced: Boolean = true,
        level: Int = 700,
        type: String = "com.google",
    ) = CalendarRow(
        PhoneCalendar(id, "Calendar", account, synced, owned = level == 700),
        type,
        owner,
        level,
    )

    private fun joined(vararg rows: CalendarRow) = joinCopies(rows.toList()).map { it.id to it.ids }

    private val apart = listOf(1L to setOf(1L), 2L to setOf(2L))

    @Test
    fun joinCopies_oneOwnerUnderTwoAccounts_keepsTheOwnersOwnRow() {
        val result = joined(row(1, "other@x.test", "owner@x.test"), row(2, "owner@x.test", "owner@x.test"))

        assertEquals(listOf(2L to setOf(1L, 2L)), result)
    }

    @Test
    fun joinCopies_unsyncedRow_losesToASyncedOne() {
        val result = joined(
            row(1, "owner@x.test", "owner@x.test", synced = false),
            row(2, "other@x.test", "owner@x.test", level = 200),
        )

        assertEquals(listOf(2L to setOf(1L, 2L)), result)
    }

    @Test
    fun joinCopies_neitherIsTheOwnersAccount_keepsTheHighestAccessThenTheLowestId() {
        val holidays = "holiday@group.x.test"

        assertEquals(
            listOf(2L to setOf(1L, 2L)),
            joined(row(1, "a@x.test", holidays, level = 200), row(2, "b@x.test", holidays, level = 600)),
        )
        assertEquals(
            listOf(1L to setOf(1L, 2L)),
            joined(row(2, "a@x.test", holidays, level = 200), row(1, "b@x.test", holidays, level = 200)),
        )
    }

    @Test
    fun joinCopies_ownedInOneAccount_staysOwned() {
        val calendars = joinCopies(
            listOf(
                row(1, "owner@x.test", "owner@x.test", synced = false),
                row(2, "other@x.test", "owner@x.test", level = 200),
            ),
        )

        assertEquals(true, calendars.single().owned)
    }

    @Test
    fun joinCopies_differentOwners_keepsEveryRow() {
        assertEquals(apart, joined(row(1, "a@x.test", "a@x.test"), row(2, "a@x.test", "b@x.test")))
    }

    @Test
    fun joinCopies_otherAccountType_keepsEveryRow() {
        assertEquals(apart, joined(row(1, "me", "me", type = "LOCAL"), row(2, "me", "me", type = "LOCAL")))
    }

    @Test
    fun joinCopies_contactsBirthdays_keepsEveryRow() {
        for (owner in listOf("#contacts@group.x.test", "addressbook#contacts@group.x.test")) {
            assertEquals(owner, apart, joined(row(1, "a@x.test", owner), row(2, "b@x.test", owner)))
        }
    }

    @Test
    fun joinCopies_noOwner_keepsEveryRow() {
        assertEquals(apart, joined(row(1, "a@x.test", ""), row(2, "b@x.test", "")))
    }
}
