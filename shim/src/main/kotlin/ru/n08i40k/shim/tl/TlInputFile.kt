package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject

@JvmInline
public value class TlInputFile(public val raw: TLObject) {
    public companion object {
        public fun small(id: Long, parts: Int, name: String): TlInputFile {
            val raw = `TLGen_InputFile_inputFile$$init`.invokeExact() as TLObject

            `TLGen_InputFile$md5_checksum$$setter`.invokeExact(raw, "")

            return fill(raw, id, parts, name)
        }

        public fun big(id: Long, parts: Int, name: String): TlInputFile =
            fill(
                `TLGen_InputFile_inputFileBig$$init`.invokeExact() as TLObject,
                id,
                parts,
                name
            )

        private fun fill(raw: TLObject, id: Long, parts: Int, name: String): TlInputFile {
            `TLGen_InputFile$id$$setter`.invokeExact(raw, id)
            `TLGen_InputFile$parts$$setter`.invokeExact(raw, parts)
            `TLGen_InputFile$name$$setter`.invokeExact(raw, name)

            return TlInputFile(raw)
        }
    }
}
