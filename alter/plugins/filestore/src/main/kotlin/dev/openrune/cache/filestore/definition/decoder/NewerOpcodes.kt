package dev.openrune.cache.filestore.definition.decoder

import dev.openrune.cache.filestore.buffer.Reader

/**
 * Helpers for definition opcodes introduced after rev 228 (ported from RuneLite's live cache loaders).
 * Rev 228 caches never emit these opcodes, so adding them is a no-op for the current game.
 */
internal object NewerOpcodes {
    /** Entity sub-op: index(u8), subId(u8), text. NPC 251, Object 100, Item ground 200. */
    fun skipSubOp(buffer: Reader) {
        buffer.readUnsignedByte()
        buffer.readUnsignedByte()
        buffer.readString()
    }

    /** Conditional op: index(u8), varp(u16), varbit(u16), min(i32), max(i32), text. NPC 252, Object 101, Item 201. */
    fun skipConditionalOp(buffer: Reader) {
        buffer.readUnsignedByte()
        buffer.readUnsignedShort()
        buffer.readUnsignedShort()
        buffer.readInt()
        buffer.readInt()
        buffer.readString()
    }

    /** Conditional sub-op: index(u8), subId(u16), varp(u16), varbit(u16), min(i32), max(i32), text. NPC 253, Object 102, Item 202. */
    fun skipConditionalSubOp(buffer: Reader) {
        buffer.readUnsignedByte()
        buffer.readUnsignedShort()
        buffer.readUnsignedShort()
        buffer.readUnsignedShort()
        buffer.readInt()
        buffer.readInt()
        buffer.readString()
    }

    /** RuneLite InputStream.readBigSmart2: u16 (32767 = -1) or, if the high bit is set, i32 & 0x7FFFFFFF. */
    fun readBigSmart2(buffer: Reader): Int {
        val peek = buffer.array()[buffer.position()].toInt()
        if (peek < 0) {
            return buffer.readInt() and Int.MAX_VALUE
        }
        val value = buffer.readUnsignedShort()
        return if (value == 32767) -1 else value
    }

    fun readSigned24(buffer: Reader): Int {
        val v = buffer.readUnsignedMedium()
        return if (v and 0x800000 != 0) v - 0x1000000 else v
    }
}
