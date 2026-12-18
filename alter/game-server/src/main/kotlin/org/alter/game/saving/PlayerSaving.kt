package org.alter.game.saving

import io.github.oshai.kotlinlogging.KotlinLogging
import net.rsprot.crypto.xtea.XteaKey
import net.rsprot.protocol.loginprot.incoming.util.AuthenticationType
import net.rsprot.protocol.loginprot.incoming.util.LoginBlock
import org.alter.game.GameContext
import org.alter.game.model.PlayerUID
import org.alter.game.model.attr.APPEARANCE_SET_ATTR
import org.alter.game.model.attr.NEW_ACCOUNT_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.saving.impl.*
import org.alter.game.saving.formats.FormatHandler
import org.bson.Document
import org.mindrot.jbcrypt.BCrypt

object PlayerSaving {

    private val logger = KotlinLogging.logger {}

    lateinit var serialization : FormatHandler

    private val documents = linkedSetOf(
        DetailSerialisation(),
        AppearanceSerialisation(),
        SkillSerialisation(),
        AttributeSerialisation(),
        TimerSerialisation(),
        ContainersSerialisation(),
        VarpSerialisation(),
    )

    fun init(gameContext: GameContext) {
        serialization = gameContext.saveFormat.createInstance("details")

        logger.info { "Player Save Format : ${gameContext.saveFormat.name}" }

        serialization.init()

    }

    fun savePlayer(player: Client) {
        if (player.arenaGuest) return
        val doc = Document().apply {
            append("loginUsername", player.loginUsername)
            append("passwordHash", player.passwordHash)
            append("previousXteas", player.currentXteaKeys.asList())

            append("attributes", Document().also { attrs ->
                documents.forEach { encoder ->
                    attrs.append(encoder.name, encoder.asDocument(player))
                }
            })
        }
        serialization.saveDocument(player, doc)
    }

    // The local launcher issues an ephemeral, one-use play ticket. No account
    // document is loaded or created, even when a display name already exists.
    @Synchronized
    fun joinLocalArena(client: Client, block: LoginBlock<*>, local:Boolean):PlayerLoadResult {
        val colony = java.lang.Boolean.getBoolean("colony")
        if (!local || !(org.alter.game.model.ArenaBounds.active || colony)) return PlayerLoadResult.INVALID_CREDENTIALS
        val ticket = java.nio.file.Path.of(if (colony) "../../rsprox/colony/local-play.ticket" else "../../rsprox/local-play.ticket")
        val fields = runCatching { java.nio.file.Files.readAllLines(ticket) }.getOrNull()
            ?: return PlayerLoadResult.INVALID_CREDENTIALS
        val auth = block.authentication as? AuthenticationType.PasswordAuthentication<*>
            ?: return PlayerLoadResult.INVALID_CREDENTIALS
        if (fields.size!=8 || fields[7].toIntOrNull() !in 0..3 || fields[4].toIntOrNull() !in 0..1 || fields[5].toIntOrNull() !in 0..23 ||
            !fields[6].matches(Regex("[A-Za-z0-9][A-Za-z0-9 ]{0,11}")) || !fields[1].matches(Regex("Guest[0-9]{6}")) ||
            !fields[1].equals(block.username,ignoreCase=true) ||
            System.currentTimeMillis()-(fields[3].toLongOrNull()?:0L) !in 0L..180000L ||
            !java.security.MessageDigest.isEqual(fields[2].toByteArray(),auth.password.asString().toByteArray())
        ) return PlayerLoadResult.INVALID_CREDENTIALS
        java.nio.file.Files.delete(ticket)
        client.arenaGuest=true
        client.username=fields[6].trim()
        client.draftSide=fields[4].toInt()
        client.draftKit=fields[5].toInt()
        client.draftMode=fields[7].toInt()
        client.uid=PlayerUID("arena-"+java.util.UUID.randomUUID())
        client.tile=if(colony) client.world.gameContext.home else if(client.draftSide==0)org.alter.game.model.Tile(2493,3010,0) else org.alter.game.model.Tile(2306,3197,0)
        if(colony){
            client.interfaces.displayMode=org.alter.game.model.interf.DisplayMode.RESIZABLE_NORMAL
        }
        client.attr[NEW_ACCOUNT_ATTR]=true
        client.attr[APPEARANCE_SET_ATTR]=true
        client.logPackets=false
        logger.info { "RuneClash guest joined without a character save." }
        return PlayerLoadResult.NEW_ACCOUNT
    }

    fun loadPlayer(client: Client, block: LoginBlock<*>): PlayerLoadResult {
        if (!PlayerDetails.playerExists(client)) {
            val registered = PlayerDetails.registerAccount(client)
            if (!registered) {
                return PlayerLoadResult.INVALID_CREDENTIALS
            }
            configureNewPlayer(client, block)
            client.uid = PlayerUID(client.loginUsername)
            savePlayer(client)
            return PlayerLoadResult.NEW_ACCOUNT
        }

        return try {

            if (PlayerDetails.getDisplayName(client.loginUsername) == null) {
                return PlayerLoadResult.INVALID_CREDENTIALS
            }

            val document = serialization.parseDocument(client)
            client.loginUsername = document.getString("loginUsername")
            client.passwordHash = document.getString("passwordHash")
            val previousXteas = document.getList("previousXteas", Any::class.java).map { it as Int }.toIntArray()

            val authentication = validateAuthentication(previousXteas, client, block)
            if (authentication != PlayerLoadResult.LOAD_ACCOUNT) {
                return authentication
            }

            client.username = PlayerDetails.getDisplayName(client.loginUsername)?.currentDisplayName?: client.loginUsername

            client.uid = PlayerUID(client.username)

            if (!loadAttributes(client, document.get("attributes", Document::class.java))) {
                return PlayerLoadResult.MALFORMED
            }

            PlayerLoadResult.LOAD_ACCOUNT
        } catch (e: Exception) {
            logger.error(e) { "Error when loading player: ${client.loginUsername}" }
            PlayerLoadResult.MALFORMED
        }
    }

    private fun validateAuthentication(previousXteas : IntArray, client: Client, block: LoginBlock<*>): PlayerLoadResult {
        when (val auth = block.authentication) {
            is AuthenticationType.PasswordAuthentication<*> -> {
                if (!BCrypt.checkpw(auth.password.asString(), client.passwordHash)) {
                    return PlayerLoadResult.INVALID_CREDENTIALS
                }
            }
            is XteaKey -> {
                if (!previousXteas.contentEquals(auth.key)) {
                    return PlayerLoadResult.INVALID_RECONNECTION
                }
            }
        }
        return PlayerLoadResult.LOAD_ACCOUNT
    }

    private fun loadAttributes(client: Client, attributes: Document?): Boolean {
        return try {
            attributes?.let {
                documents.forEach { decoder ->
                    attributes.get(decoder.name, Document::class.java)?.let { attrDoc ->
                        decoder.fromDocument(client, attrDoc)
                    } ?: return false
                }
            } ?: return false
            true
        } catch (e: Exception) {
            logger.error(e) { "Failed to decode attributes for client: ${client.loginUsername}" }
            false
        }
    }
    private fun configureNewPlayer(client: Client, block: LoginBlock<*>) {
        client.attr.put(NEW_ACCOUNT_ATTR, true)
        client.attr.put(APPEARANCE_SET_ATTR, false)

        if (block.authentication is AuthenticationType.PasswordAuthentication<*>) {
            val passwordAuth = block.authentication as AuthenticationType.PasswordAuthentication<*>
            client.passwordHash = BCrypt.hashpw(passwordAuth.password.asString(), BCrypt.gensalt(16))
        }
        client.tile = client.world.gameContext.home
    }
}
