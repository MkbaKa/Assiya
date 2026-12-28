package github.mkbaka.assiya.common.parser

import github.mkbaka.assiya.common.parser.part.AttributeSourcePart
import github.mkbaka.assiya.common.parser.part.AttributeSourcePartParser

class DefaultAttributeParser(
    partParsers: List<AttributeSourcePartParser>
) : AttributeParser {

    private val parsers = partParsers.associateBy { it.type }

    override fun parse(parts: List<AttributeSourcePart>): AttributeParsedSource {
        if (parts.isEmpty()) return AttributeParsedSource.EMPTY
        if (parts.size == 1) {
            val part = parts[0]
            return parsers[part.type]?.parse(part) ?: AttributeParsedSource.EMPTY
        }

        val results = arrayListOf<AttributeParsedSource.Part>()

        for (part in parts) {
            val parser = parsers[part.type] ?: continue

            val parsed = parser.parse(part)

            results += parsed.parts
        }

        return AttributeParsedSource(results)
    }

}
