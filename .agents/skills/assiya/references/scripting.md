# 给属性绑定 Groovy 脚本

从服主希望看到的结果倒推. 只增加一个读取别名就改 `names`. 只存数值供其他属性使用就配置 `reader`. 如果只是新增一种独立伤害, 服内已有默认 `attribute/fight/attack` 时可直接复用, 它用当前属性 ID 记账. 需要新计算或副作用时再写脚本.

下文路径相对 `plugins/Assiya/`. 示例为可分别添加的文件, 先确认没有重名属性, 公式或脚本. 读取组和条件见 [配置](configuration.md), 组件取值和取消语义见 [组件](components.md).

- [绑定方法和执行顺序](scripts/triggers.md): 选 triggers, handler, priority 和 always-run.
- [攻击与防御](scripts/frost.md): 配套的霜击, 霜抗, 倍率公式和结算消息.
- [概率和公式](scripts/calculation.md): 扣抵抗, 传变量, 核对额外伤害和总伤害.
- [定时恢复](scripts/timer.md): 检查战斗状态, 切到玩家所属线程.
- [刷新时派生属性](scripts/update.md): 替换同一来源, 卸装时清理.
- [击杀时治疗](scripts/kill.md): 只在击杀时恢复生命.
- [交付和故障定位](scripts/checks.md): 区分文件核对, 加载成功和实际触发.
