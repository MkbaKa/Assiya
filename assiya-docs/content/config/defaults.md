# 默认属性与条件

*默认属性大多使用 `default` 读取组；「几率」类的触发属性使用 `percent` 读取组。*

## 按实体类型设置默认属性和投射物继承

`config.yml` 中的两份排除列表分别控制生物自带的属性和投射物发射时复制的属性。缺少某个列表时使用下方默认值。自定义列表会整体替换对应的默认列表。要取消这类限制，把对应的列表写成 `[]`，例如 `excluded-types: []`。

```yaml
default-attributes:
  priority: 80
  excluded-entity-types:
    - 'minecraft:armor_stand'
  player:
    - '生命上限 100'
  # entity:
  #   - '生命上限 20'

projectile-inheritance:
  excluded-types:
    - 'minecraft:snowball'
    - 'minecraft:egg'
    - 'minecraft:ender_pearl'
    - 'minecraft:experience_bottle'
```

- 玩家使用 `default-attributes.player`。其他生物使用 `default-attributes.entity`，默认未启用。启用后，`excluded-entity-types` 中的生物仍不获得这份属性，默认排除盔甲架。
- `projectile-inheritance.excluded-types` 默认让雪球、鸡蛋、末影珍珠和经验瓶跳过射手属性复制。它们仍可拥有自己的属性、记录蓄力并正常命中。箭和三叉戟默认继承，详见[投射物命中时的属性](../tutorial/trigger-attack.md#投射物命中时的属性)。

修改后执行 `/assiya reload all`。对于已有属性会话的生物，加入排除列表会移除自动添加的默认属性源，移出列表会按当前配置重新应用。投射物的列表只影响新发射的投射物。重载不会清除飞行中的箭从射手继承的同名默认属性源。

两份列表都可以省略原版类型的 `minecraft:` 前缀。例如 `pig` 和 `minecraft:pig` 都只匹配原版猪，`egg` 和 `minecraft:egg` 都只匹配原版鸡蛋。模组类型需要写完整 ID，例如 `examplemod:pig`。1.12.2 的原版经验瓶也填写 `experience_bottle` 或 `minecraft:experience_bottle`。

只有服务端提供独立注册 ID 时，才能区分不同模组的同名实体。若服务端只返回共享的 `UNKNOWN` 且无法取得注册 ID，列表无法单独匹配该类型。

## 默认属性

可以通过标签快速选择属性，如果选择了好几个标签，会显示同时符合条件的属性。
<AttrCatalog
  placeholder="搜索属性 ID 或读取名（如 crit / 暴击 / 护甲）..."
  :tag-order="[
    '攻击触发', '受击触发', '更新触发', '定时触发',
    '物理', 'PVP', 'PVE', '真实伤害',
    '护甲', '暴击', '吸血', '闪避', '远程', '反弹',
    '雷击', '燃烧', '冰冻', '生命', '移动'
  ]"
  :items="[
    { id: 'physical-attack', names: ['物理伤害', '攻击力'], tags: ['物理', '攻击触发'], priority: 100, file: 'fight/attack.yml', desc: '增加伤害' },
    { id: 'pvp-attack', names: ['PVP伤害'], tags: ['PVP', '攻击触发'], priority: 110, file: 'fight/attack.yml', desc: '攻击玩家时增加伤害' },
    { id: 'pve-attack', names: ['PVE伤害'], tags: ['PVE', '攻击触发'], priority: 120, file: 'fight/attack.yml', desc: '攻击非玩家时增加伤害' },
    { id: 'lightning', names: ['雷击几率'], tags: ['雷击', '攻击触发'], priority: 150, file: 'fight/lightning.yml', desc: '攻击时有几率召唤闪电特效，并造成雷击伤害' },
    { id: 'vampire', names: ['吸血几率'], tags: ['吸血', '攻击触发'], priority: 160, file: 'fight/vampire.yml', desc: '攻击时有概率触发吸血' },
    { id: 'crit', names: ['暴击几率'], tags: ['暴击', '攻击触发'], priority: 300, file: 'fight/crit.yml', desc: '攻击时有概率触发暴击' },
    { id: 'fire', names: ['燃烧几率'], tags: ['燃烧', '攻击触发'], priority: 320, file: 'misc.yml', desc: '攻击时有几率点燃目标，并造成燃烧伤害（点燃只是个特效）' },
    { id: 'frozen', names: ['冰冻几率'], tags: ['冰冻', '攻击触发'], priority: 330, file: 'misc.yml', desc: '攻击时有几率降低目标的移动速度' },
    { id: 'real-attack', names: ['真实伤害'], tags: ['真实伤害', '攻击触发'], priority: 340, file: 'fight/attack.yml', desc: '不被防御减免的伤害值' },
    { id: 'dodge', names: ['闪避几率'], tags: ['闪避', '受击触发'], priority: 0, file: 'fight/dodge.yml', desc: '受到攻击有概率触发闪避，免疫此次伤害' },
    { id: 'remote-immune', names: ['远程免疫', '箭伤免疫率'], tags: ['闪避', '远程', '受击触发'], priority: 10, file: 'misc.yml', desc: '只针对远程伤害的闪避几率' },
    { id: 'physical-defense', names: ['物理防御', '防御力'], tags: ['物理', '受击触发'], priority: 200, file: 'fight/attack.yml', desc: '减免物理伤害，如果伤害小于防御值，那么伤害会变成 0 而不是负数' },
    { id: 'pvp-defense', names: ['PVP防御'], tags: ['PVP', '受击触发'], priority: 210, file: 'fight/attack.yml', desc: '抵消 PVP 伤害' },
    { id: 'pve-defense', names: ['PVE防御'], tags: ['PVE', '受击触发'], priority: 220, file: 'fight/attack.yml', desc: '抵消 PVE 伤害' },
    { id: 'armor', names: ['护甲', '护甲值'], tags: ['护甲', '受击触发'], priority: 250, file: 'fight/armor.yml', desc: '受到攻击时按 <code>armor</code> 公式计算减伤值' },
    { id: 'reflection', names: ['反弹几率'], tags: ['反弹', '受击触发'], priority: 310, file: 'misc.yml', desc: '受到攻击时有几率反弹伤害' },
    { id: 'max-health', names: ['生命上限', '生命力'], tags: ['生命', '更新触发'], priority: 100, file: 'misc.yml', desc: '增加生命上限' },
    { id: 'moving', names: ['移动速度', '移速加成'], tags: ['移动', '更新触发'], priority: 110, file: 'misc.yml', desc: '按百分比增加移动速度，<code>移动速度: 10</code> 表示快 10%' },
    { id: 'health-regain', names: ['生命恢复'], tags: ['生命', '定时触发'], priority: 100, file: 'misc.yml', desc: '每秒恢复生命' },
    { id: 'hit', names: ['命中几率'], tags: ['闪避'], priority: null, file: 'fight/dodge.yml', desc: '降低对方的闪避几率' },
    { id: 'sunder-armor', names: ['破甲几率'], tags: ['护甲'], priority: null, file: 'fight/armor.yml', desc: '攻击时有几率让对方的护甲不参与计算' },
    { id: 'see-through', names: ['护甲穿透'], tags: ['护甲'], priority: null, file: 'fight/armor.yml', desc: '降低对方护甲在公式中的数值' },
    { id: 'crit-rate', names: ['暴伤倍率'], tags: ['暴击'], priority: null, file: 'fight/crit.yml', desc: '触发暴击后百分比增加伤害' },
    { id: 'crit-resist', names: ['暴击抵抗'], tags: ['暴击'], priority: null, file: 'fight/crit.yml', desc: '抵消暴击几率' },
    { id: 'crit-dodge', names: ['暴击闪避'], tags: ['暴击'], priority: null, file: 'fight/crit.yml', desc: '对方暴击时，有几率让这次暴击无效' },
    { id: 'crit-damage-resist', names: ['暴伤抵抗'], tags: ['暴击'], priority: null, file: 'fight/crit.yml', desc: '抵消暴伤倍率' },
    { id: 'lightning-damage', names: ['雷击伤害'], tags: ['雷击'], priority: null, file: 'fight/lightning.yml', desc: '雷击造成的额外伤害' },
    { id: 'vampire-rate', names: ['吸血倍率'], tags: ['吸血'], priority: null, file: 'fight/vampire.yml', desc: '触发吸血后，按此次伤害的百分比回复血量' },
    { id: 'vampire-resist', names: ['吸血抵抗'], tags: ['吸血'], priority: null, file: 'fight/vampire.yml', desc: '抵消吸血几率' },
    { id: 'vampire-dodge', names: ['吸血闪避'], tags: ['吸血'], priority: null, file: 'fight/vampire.yml', desc: '对方吸血时，有几率让这次吸血无效' },
    { id: 'reflection-rate', names: ['反弹倍率'], tags: ['反弹'], priority: null, file: 'misc.yml', desc: '反弹当前总伤害的百分之多少' },
    { id: 'fire-damage', names: ['燃烧伤害'], tags: ['燃烧'], priority: null, file: 'misc.yml', desc: '点燃时造成的额外伤害' },
    { id: 'fire-time', names: ['燃烧时间'], tags: ['燃烧'], priority: null, file: 'misc.yml', desc: '在基础 3 秒上增加的燃烧时间' },
    { id: 'frozen-intensity', names: ['冰冻强度'], tags: ['冰冻'], priority: null, file: 'misc.yml', desc: '降低移动速度的百分比' },
    { id: 'frozen-time', names: ['冰冻时间'], tags: ['冰冻'], priority: null, file: 'misc.yml', desc: '在基础 3 秒上增加的减速时间' }
  ]"
/>

## 默认条件

<SyntaxBar
  label="配置文件"
  syntax="condition/*.yml"
  path="plugins/Assiya/condition/example.yml"
/>

<ConditionCatalog
  :items="[
    {
      id: 'level-require', name: '等级需求', names: ['等级需求', 'Lv.'], reader: 'default',
      desc: '检查玩家的原版经验等级，可以设置最低等级或等级区间。',
      examples: [
        { code: '等级需求: 10', description: '至少 10 级' },
        { code: '等级需求: 10-20', description: '10～20 级' }
      ],
      note: '非玩家实体默认通过。'
    },
    {
      id: 'permission', name: '权限需求', names: ['权限需求', '职业'], reader: 'text',
      desc: '检查玩家是否拥有指定权限节点。多个权限用斜杠 / 分隔，拥有其中任意一个即可通过。',
      examples: [
        { code: '职业: 战士/法师/弓箭手', description: '拥有任意一个权限即可' }
      ]
    },
    {
      id: 'equipment-slot', name: '装备槽位', names: ['装备槽位', '装备类型'], reader: 'text',
      desc: '限制物品所在的装备槽位。多个槽位用斜杠 / 分隔，在其中任意一个槽位即可通过。',
      examples: [
        { code: '装备槽位: 主手/副手', description: '主手或副手' },
        { code: '装备槽位: 双持', description: '与上一条写法相同' }
      ],
      values: ['主手', '副手', '双持', '头盔', '衣服', '裤子', '鞋子'],
      note: '双持表示主手或副手。'
    }
  ]"
/>
