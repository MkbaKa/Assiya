package github.mkbaka.assiya.common.parser.text

class Trie private constructor(
    private val root: Node
) {

    /**
     * 按名称起点和长度升序返回候选规则. 同名按注册顺序, 每条规则只返回一次.
     */
    fun find(line: String): List<TextRule> {
        var found: ArrayList<TextRule>? = null
        for (start in line.indices) {
            var node = root
            for (i in start until line.length) {
                node = node.children[line[i]] ?: break
                if (node.rules.isEmpty()) continue
                val rules = found ?: ArrayList<TextRule>(1).also { found = it }
                for (rule in node.rules) {
                    if (rule !in rules) rules.add(rule)
                }
            }
        }
        return found ?: emptyList()
    }

    private data class Node(
        val children: MutableMap<Char, Node> = hashMapOf(),
        val rules: MutableList<TextRule> = arrayListOf()
    )

    companion object {

        fun build(rules: List<TextRule>): Trie {
            val root = Node()

            for (rule in rules) {
                for (name in rule.names) {
                    var current = root
                    for (char in name) {
                        current = current.children.computeIfAbsent(char) { Node() }
                    }
                    current.rules += rule
                }
            }

            return Trie(root)
        }

    }

}
