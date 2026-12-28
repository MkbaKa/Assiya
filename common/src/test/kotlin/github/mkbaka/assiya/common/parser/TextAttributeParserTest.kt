package github.mkbaka.assiya.common.parser

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Value
import github.mkbaka.assiya.common.operation.NumberOperations
import github.mkbaka.assiya.common.operation.Operation
import github.mkbaka.assiya.common.parser.part.MapAttributeSourcePart
import github.mkbaka.assiya.common.parser.part.TextAttributeSourcePart
import github.mkbaka.assiya.common.parser.part.TextAttributeSourcePartParser
import github.mkbaka.assiya.common.parser.text.TextPatternTemplate
import github.mkbaka.assiya.common.parser.text.TextRule
import github.mkbaka.assiya.common.parser.text.Trie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextAttributeParserTest {

    private val capture = Capture.of(mapOf("value" to Capture.Entry(NumberOperations.Add, Value.Number)))
    private val patterns = listOf(TextPatternTemplate("{name} <value>"))

    @Test
    fun findPreservesOffsetsWhileParserOrdersDistinctRulesByNameStart() {
        fun rule(id: String, vararg names: String) =
            TextRule(names.toList(), capture, patterns, TextRule.Target.Attribute(id, capture))

        val full = rule("full", "abc")
        val prefix = rule("prefix", "a", "ab")
        val middle = rule("middle", "b")
        val other = rule("other", "b")
        val trie = Trie.build(listOf(full, middle, other, prefix))

        assertEquals(
            listOf(
                Trie.Candidate(prefix, 0),
                Trie.Candidate(middle, 1),
                Trie.Candidate(other, 1),
                Trie.Candidate(full, 0),
                Trie.Candidate(prefix, 3)
            ),
            trie.find("abca")
        )
        assertEquals(listOf(prefix, full, middle, other), trie.rulesFor("abca"))
        assertTrue(trie.rulesFor("xyz").isEmpty())
    }

    @Test
    fun skippedLinesKeepOriginalPathsAndRepeatedMatchesStayInTheSameConditionScope() {
        val rules = RuleSet(
            attributes = listOf(Rule("attack", capture, listOf("攻击"), patterns)),
            conditions = listOf(Rule("level", capture, listOf("等级"), patterns))
        )
        val parser = DefaultAttributeParser(listOf(TextAttributeSourcePartParser.compile(rules)))
        val lines = listOf("", "攻击 3 攻击 5 等级 10", "说明", "攻击", "攻击 7", "等级 2")
        val source = parser.parse(listOf(TextAttributeSourcePart(lines)))
        val part = source.parts.single()

        assertEquals(listOf("1.0", "1.1", "4.0"), part.attributes.keys.toList())
        assertEquals(listOf("1"), part.conditions.first().paths)
        assertTrue(part.conditions.last().paths.isEmpty())
        assertEquals(7.0, source.resolve(booleanArrayOf(false, true)).getValue("attack").status["value"])
        assertTrue(source.resolve(booleanArrayOf(true, false)).isEmpty())
        assertEquals(15.0, source.resolve().getValue("attack").status["value"])
    }

    @Test
    fun failedSingleCaptureDoesNotHideLaterValuesBeforeTheName() {
        val roman = Value.RomanNumber(listOf('I', 'X')) { if (it == 'I') 1 else null }
        val values = Capture.of(mapOf("value" to Capture.Entry(NumberOperations.Add, roman)))
        val rule = Rule("armor", values, listOf("护甲"), listOf(TextPatternTemplate("<value> {name}")))
        val parser = TextAttributeSourcePartParser.compile(RuleSet(listOf(rule), emptyList()))

        val matches = parser.parseLine("X 护甲 II 护甲 I 护甲")
        assertEquals(listOf(2.0, 1.0), matches.map { it.captures["value"] })
    }

    @Test
    fun singleContributionStillInvokesItsOperationOnce() {
        var calls = 0
        val operation = Operation<Double> { current, incoming ->
            calls++
            assertNull(current)
            incoming * 2
        }
        val custom = Capture.of(mapOf("value" to Capture.Entry(operation, Value.Number)))
        val rule = Rule("attack", custom, listOf("攻击"), patterns)
        val textParser = TextAttributeSourcePartParser.compile(RuleSet(listOf(rule), emptyList()))
        val parser = DefaultAttributeParser(listOf(textParser))
        val source = parser.parse(listOf(TextAttributeSourcePart(listOf("攻击 4"))))

        assertEquals(8.0, source.resolve().getValue("attack").status["value"])
        assertEquals(1, calls)
    }

    @Test
    fun unsupportedPartIsSkippedAloneAndBetweenTextParts() {
        val rule = Rule("attack", capture, listOf("攻击"), patterns)
        val textParser = TextAttributeSourcePartParser.compile(RuleSet(listOf(rule), emptyList()))
        val parser = DefaultAttributeParser(listOf(textParser))
        val text = TextAttributeSourcePart(listOf("攻击 4"))
        val unsupported = MapAttributeSourcePart(emptyList())

        assertTrue(parser.parse(listOf(unsupported)).parts.isEmpty())
        val source = parser.parse(listOf(text, unsupported, text))
        assertEquals(8.0, source.resolve().getValue("attack").status["value"])
    }
}
