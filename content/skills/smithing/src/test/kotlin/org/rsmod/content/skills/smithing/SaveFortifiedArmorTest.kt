@file:OptIn(UncheckedType::class)

package org.rsmod.content.skills.smithing

import java.nio.file.Path
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.rsmod.api.account.character.CharacterMetadataList
import org.rsmod.api.account.character.inv.CharacterInventoryApplier
import org.rsmod.api.account.character.inv.CharacterInventoryPipeline
import org.rsmod.api.account.character.main.CharacterAccountData
import org.rsmod.api.db.DatabaseConfig
import org.rsmod.api.db.DatabaseConnection
import org.rsmod.api.db.migration.FlywayMigration
import org.rsmod.api.db.sqlite.SqliteConnection
import org.rsmod.api.db.sqlite.SqliteDatabase
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.bonus.WornBonuses
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.inv.InvTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.UncheckedType

/** Saves a player to a real database file, closes it, and loads them again as a new player. */
class SaveFortifiedArmorTest {
    @Test
    fun `plates are still on the armor after logging out and back in`(@TempDir directory: Path) {
        val config = DatabaseConfig("jdbc:sqlite:", directory.resolve("game.db").toString(), "", "")
        FlywayMigration(config).migrate()

        val game = TestGame()
        val player = game.player
        val plates =
            arrayOf(
                ShardMetal.Runite.enchantedPlate,
                ShardMetal.Steel.enchantedPlate,
                ShardMetal.Iron.fortifiedPlate,
            )
        player.worn[Wearpos.Torso.slot] = InvObj(TestGame.PLATEBODY, 1)
        plates.forEachIndexed { slot, plate -> player.inv[slot] = InvObj(plate) }
        plates.indices.forEach { game.useOnWorn(it, Wearpos.Torso) }
        // Another piece that is not worn at the moment.
        val held = InvObj(TestGame.PLATEBODY, 1)
        player.inv[27] =
            FortifiedArmor.withFortifications(held, listOf(Fortification.EnchantedMithril))

        config.use { it.insertCharacter() }
        config.use { pipeline(player).save(it, player, CHARACTER) }

        val loaded = game.createPlayer()
        config.use { connection ->
            val metadata = CharacterMetadataList(accountData(), mutableListOf())
            pipeline(player).append(connection, metadata)
            metadata.forEach { it.apply(loaded) }
        }

        assertEquals(player.worn.toList(), loaded.worn.toList())
        assertEquals(player.inv.toList(), loaded.inv.toList())
        val expected =
            listOf(Fortification.EnchantedRunite, Fortification.EnchantedSteel, Fortification.Iron)
        val worn = loaded.worn[Wearpos.Torso.slot]
        assertEquals(expected, FortifiedArmor.fortifications(worn, Wearpos.Torso))

        val bonuses = game.get(WornBonuses::class.java).calculate(loaded)
        assertEquals(listOf(6, 4, 4), listOf(bonuses.defStab, bonuses.offStab, bonuses.meleeStr))

        game.client.sent.clear()
        game.logIn(loaded)
        assertEquals(listOf("+5.5" to 0x00ffff), game.shownNumbers())
    }

    private fun pipeline(player: Player): CharacterInventoryPipeline {
        val types = listOf(player.inv.type, player.worn.type)
        val invTypes = InvTypeList(types.associateBy { it.id }.toMutableMap())
        return CharacterInventoryPipeline(CharacterInventoryApplier(invTypes))
    }

    /** Opens the file, does something with it, and closes it again. */
    private fun DatabaseConfig.use(block: (DatabaseConnection) -> Unit) {
        val database = SqliteDatabase()
        database.connect(SqliteConnection(this))
        try {
            runBlocking { database.withTransaction(block) }
        } finally {
            database.close()
        }
    }

    private fun DatabaseConnection.insertCharacter() {
        val statements =
            listOf(
                "INSERT INTO accounts (id, login_username, password_hash) VALUES (1, 'test', '-')",
                "INSERT INTO characters (id, account_id, realm_id) VALUES ($CHARACTER, 1, 1)",
            )
        for (sql in statements) {
            prepareStatement(sql).use { it.executeUpdate() }
        }
    }

    private fun accountData() =
        CharacterAccountData(
            realm = 1,
            accountId = 1,
            characterId = CHARACTER,
            loginName = "test",
            displayName = null,
            hashedPassword = "-",
            email = null,
            members = true,
            modLevel = null,
            twofaEnabled = false,
            twofaSecret = null,
            twofaLastVerified = null,
            knownDevice = null,
            worldId = null,
            coordX = 3200,
            coordZ = 3200,
            coordLevel = 0,
            varps = emptyMap(),
            createdAt = null,
            lastLogin = null,
            lastLogout = null,
            mutedUntil = null,
            bannedUntil = null,
            runEnergy = 0,
            xpRate = 1.0,
        )

    private companion object {
        private const val CHARACTER = 7
    }
}
