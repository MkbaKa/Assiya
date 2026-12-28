![logo.png](../../public/logo.png)

# 这是什么？

Assiya 一款基于 Kotlin 编写、且**完全开源**的属性系统

具有以下显而易见的特征：

- 高度客制化的属性、条件、读取规则与执行逻辑等内容。 可以真正意义上的定义一个属性创造后的行为。
  - 属性值不必局限于数值，还可以是文本、罗马数字等等格式，或是拓展自己想要的类型？

- 独立于 Bukkit API 的伤害过程处理，以实现各种奇思妙想。
  - ~~可能需要一定兼容生态，目前该部分内容仅深度兼容了 MythicMobs~~。

- 具有较高性能的异步属性数据处理与物品属性解析，以及非侵入式的生命系统（即与其他插件增加的生命值共存）。

## 环境需求

### 已经过测试的核心与版本

| 服务端核心 | 测试环境 |
| :--- | :--- |
| **Paper** | `1.12.2` · `1.21.11` · `26.3` |
| **Folia** | `1.21.11` |
| **Spigot** | 不受支持 |

### 前置插件

<ParamList
  :items="[
    { name: 'PlaceholderAPI', required: '必备', type: 'depend', desc: '提供占位符读取' },
    { name: 'MythicMobs', default: '可选', type: 'v4 / v5', desc: '怪物属性与技能、条件' },
    { name: 'NeigeItems', default: '可选', type: 'NBT 读取', desc: 'NBT 读取' }
  ]"
/>

## 想上手试试？

- 从 [Github Release](https://github.com/MkbaKa/Assiya/releases) 下载插件
- 关闭服务器，安装后尝试[为物品添加属性](./quick-start)

## 目录结构

```text
Assiya/
├── config.yml          # 全局设置
├── attribute/          # 属性配置
├── condition/          # 条件配置
├── formula/            # 公式配置
├── lang/               # 语言文件
├── reader/             # 读取组配置
└── scripts/            # 自定义脚本
```

## 交流群

[点击加入](https://qm.qq.com/q/ipJqBPMpji)
