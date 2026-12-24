# 用 NBT 只限制一部分加成

安装启用 NeigeItems 后, 在其物品库中配置. `assiya` 必须直接位于物品 NBT 根下. 下例只有 15% 的攻击力加成要求同时达到 30 级和拥有 `warrior` 权限:

```yaml
warrior-sword:
  material: IRON_SWORD
  name: '&f战士剑'
  nbt:
    assiya:
      attributes:
        bonus:
          physical-attack:
            value: (Int) 10
            percent: (Int) 15
          max-health:
            value: (Int) 20
      conditions:
        - paths: [bonus.physical-attack.percent]
          conditions:
            - key: level-require
              value: (Int) 30
            - key: permission
              value: warrior
```

- `attributes` 下依次写不含点号的分组 ID, 属性 ID, 捕获名和值. 不能直接写 `physical-attack: 10`. 未注册的 ID 和未声明的捕获名会被忽略. 只能写 `captures`, 不写派生的 `total`. 数字配数值合并时直转 Double, 其余先转文本再按 `format` 解析.
- 外层 `conditions` 是记录列表, 每条都填 `paths` 和内层 `conditions` 列表. 内层 `key` 填条件 ID, 参数填该条件读取组的捕获名, 例如等级区间用 `min` 与 `max`.
- 任一条件失败就剔除所列路径. `paths: []` 排除整个 NBT 来源, `[bonus]` 排除整组, `[bonus.physical-attack]` 排除整条攻击力. 示例只排除 `percent`, 所以 20 级战士仍获得 10 点攻击力和 20 点生命上限.

手持或穿戴物品后, 用 `/assiya status Steve` 核对属性. 找不到键名时查[属性 ID](catalog.md), [读取组](readers.md)和[条件 ID](conditions.md).
