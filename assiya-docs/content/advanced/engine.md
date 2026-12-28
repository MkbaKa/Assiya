# 属性管理

调用 `AssiyaAPI.addAttribute` 后，经过解析、条件判断的结果会交由 `AttributeEngine` 调度执行。

每个属性会话都有自己的队列。引擎按顺序处理发往同一会话的操作，其他线程可以在更新期间读取上一次发布的快照。

`UpdateSource`、`ModifySource` 和 `RemoveSource` 先进入待处理列表，直到引擎收到 `Refresh`。临时来源到期时会独立发起更新，不会同时提交待处理列表里的其他操作。

下图展示了一次成功刷新的顺序。

```mermaid
sequenceDiagram
    participant A as 提交线程 A
    participant B as 提交线程 B
    participant E as AttributeEngine<br/>消息处理协程
    participant S as 只读快照
    participant R as 读取线程

    A-)E: UpdateSource（更新属性源）
    E->>E: 加入待处理列表
    B-)E: RemoveSource（移除属性源）
    E->>E: 加入待处理列表
    Note over E,S: 操作暂未执行，仍然提供上一次的快照
    R->>S: 读取属性值
    S-->>R: 上一次刷新后的结果

    A-)E: Refresh
    activate E
    E->>E: 取出并清空待处理列表
    loop 按列表顺序执行累计的操作
        E->>E: 更新或移除属性源
    end
    E->>E: 合并受影响的属性，生成最终结果
    E->>S: 发布新的 AttributeEngineSnapshot
    deactivate E

    R->>S: 读取属性值
    S-->>R: 本次刷新后的结果
    B-)E: UpdateSource（下一次属性操作）
    E->>E: 加入待处理列表，等待下一次 Refresh
```

当累计的命令消费完后，`AttributeEngine` 会根据这次影响的所有属性源/值计算出一份最终结果，也就是 `AttributeEngineSnapshot` 属性快照。

如果整轮更新被取消或合并失败，已发布的快照保持不变，本轮改动也不会留到下次刷新。单个来源的删除被否决时，该来源仍保留，其他操作可以正常提交。更新回调的读取时机见[处理器与组件](../dev/misc-api/handler.md#内置处理器)。

从已发布的快照读取属性时，属性容器复用已经合并的 `Status`，读取组仍会在读取时计算 placeholder。自定义 `Operation` 不会随每次查询重新执行。如果数值需要跟随外部状态变化，请在状态变化时更新对应的属性源。处理器临时增加某项属性时，只有该属性会重新合并。
