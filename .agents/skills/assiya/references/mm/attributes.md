# MM 怪物成长与属性源

## 出生自带属性, 按等级成长

```yaml
TrainingZombie:
  Type: ZOMBIE
  Health: 200
  calculator-attribute: true
  attributes:
    - "物理伤害: ${50 + <level> * 15}"
    - "护甲: ${min(80, 10 + <level> * 2)}"
    - "暴击几率: 25"
```

固定文本只需 `attributes` 列表. `calculator-attribute` 默认关闭, 开启后在 `${...}` 中用 `<level>` 和 min / max / random 等函数. 2 级时示例应提供物理伤害 80, 护甲 14, 暴击几率 25. 生成时的来源为 `assiya:mythic-mobs:attributes`, 优先级取 Assiya 的 `config.yml` 中的 `mythicmobs.source-priority`, 默认 100. 修改后用新生成的怪物核对.

## 给实体加状态, 移除或复制属性

```yaml
Rage:
  Skills:
    - assiya:add-attr{s=boss_rage;d=100;p=200;物理伤害=20+<caster.level>*5;暴击几率=30} @self
Calm:
  Skills:
    - assiya:take-attr{s=boss_rage} @self
CopyToTarget:
  Skills:
    - assiya:extend-attr{reverse=true;d=200} @target
```

- `assiya:add-attr` (别名 `assiya:addattr`): `source/s` 默认为随机 UUID. 同一实体的同名来源整份替换, 需要刷新或提前移除时写固定名称. `priority/p` 默认 200. `duration/d` 为 tick, 100 tick 通常为 5 秒, 默认 -1 持续至死亡或下线.
- `assiya:take-attr` (`assiya:takeattr`): 必填 `source/s`, 在持有来源的实体上移除. 刚提交增删就查可能读到旧值, 待属性更新后再查.
- `assiya:extend-attr` (`assiya:extendattr`): 复制当前属性, `duration/d` 同上. 默认 `reverse=false` 是施法者继承目标, 所以召唤物的出生技能写 `- assiya:extendattr @owner ~onSpawn`. 上例 `reverse=true` 则把施法者的属性复制给目标.

属性键可写 id 或读取名, 优先匹配 id (忽略大小写), 读取名精确匹配. 普通词条如 `物理伤害=50%` 走文本解析. 要直接指定捕获组, 写 `物理伤害|min=80;physical-attack|max=120`. 先核对本服属性的读取名和捕获组, 见 [配置](../configuration.md).
