# MM 伤害与快照

## 只改变一次伤害

在 `Mobs/*.yml` 配置受击目标:

```yaml
TrainingZombie:
  Type: ZOMBIE
  Health: 200
  Skills:
    - skill{s=OnHeavyStrike} @self ~onDamaged
```

在 `Skills/*.yml` 定义以下两个技能. 让攻击方对训练僵尸施放 `HeavyStrike`, 由 `OnHeavyStrike` 检查重击标记. 成功时附近玩家看到消息. 普通攻击没有这个标记.

```yaml
HeavyStrike:
  Skills:
    - assiya:dm{attack-kind=heavy;物理伤害=150;da=闪避几率;im=true;pkb=true} @target
OnHeavyStrike:
  TriggerConditions:
    - assiya:check-data{k=attack-kind;v=heavy} true
  Skills:
    - message{m="受到了重击"} @PlayersInRadius{r=10}
```

`assiya:damage-meta` (别名 `assiya:damagemeta`, `assiya:dm`) 对生物执行一次属性伤害. 上例额外增加 150 物理伤害, 实际扣血还受其他属性影响. 除固定参数外, 匹配的属性参与本次攻击, 所有额外参数都写入本次伤害的 `CustomDataComponent`.

| 参数及别名 | 默认值与作用 |
|---|---|
| attacker / player / from / source | 默认施法者. 指定玩家优先用在线玩家名, 查不到会回退施法者. 使用 UUID 前先核对当前版本是否支持字符串 UUID |
| clear / c / isClear | false. true 从空面板开始, 只用技能行提供的攻击属性 |
| overwrite / ow | false 为累加, true 覆盖同名属性, 保留其他属性 |
| usableAttribute / ua | 缺省不限. 按英文逗号列出允许执行的攻防属性, 如 `ua=物理伤害,护甲`. 全部匹配不到伤害处理逻辑时本次技能失败 |
| disableAttribute / da | 默认无. 禁用列出的属性, 如 `da=闪避几率,反弹几率`. 与白名单重叠时禁用优先. 两种名单只控制执行, 不删除属性值 |
| ignoreImmunity / im / pi / ii | false. true 忽略目标已有无敌帧 |
| preventKnockback / pkb / pk | false. true 取消原版击退 |
| noDamageTicks / ndt | 默认 20 tick, 控制本次受击后的无敌帧. 连击中间段可设 0 |
| signal / s | 默认无. 结算后扣血前向目标发 MM 信号, 可读 `<skill.var.damage-amount>` |
| postAttackSkill / postAttack / pas | 默认无. 伤害执行后调用指定 MM 技能 |

属性键可写 id 或读取名, 例如 `物理伤害|min=80;physical-attack|max=120`. 检查暴击或其他触发效果时见 [条件与伤害数据键](conditions.md).

## 起手存快照, 延迟分段派发

```yaml
MarkDetonate:
  Skills:
    - assiya:ds{i=mark_1;物理伤害=120;da=反弹几率} @target
    - delay 10
    - assiya:dsd{i=mark_1;im=true;pkb=true;ndt=0} @target
    - delay 10
    - assiya:dsd{i=mark_1;im=true;pkb=false;ndt=10} @target
```

1. `assiya:damage-snapshot` (`assiya:damagesnapshot`, `assiya:ds`) 只存档, 必填 `id/i`. 快照存在选中实体的会话中, 同名覆盖. 使用临时词条及名单时核对所装版本的快照参数, 特别是 `clear`, `overwrite`, `ua`, `da`. 选中敌人时不要假定存下的是施法者面板.
2. `assiya:damage-snapshot-dispatch` (`assiya:damagesnapshotdispatch`, `assiya:dsd`) 必须对同一实体使用同一 `id/i`. 每段复制快照, 结合受击方实时防御结算. `im`, `pkb`, `ndt`, `signal`, `pas` 同上. 若延迟期间换了目标, 即使都写 `@target` 也可能取不到快照.
