# 政府职位扩展 API

本文说明 WDER 国家政府职位注册服务。当前 API 位于 `com.thatguycy.worlddynamicsengine.api.government`，服务由 Bukkit `ServicesManager` 发布。

## 获取服务

```java
GovernmentPositionRegistry positions = getServer().getServicesManager()
        .load(GovernmentPositionRegistry.class);
if (positions == null) {
    getLogger().warning("WDER government position API is unavailable.");
    return;
}
```

服务在 WDER 启动并完成国家管理器初始化后可用。扩展应在 WDER 正常启用时查询服务，并在 `onDisable` 中注销自己注册的职位。

## 注册职位

```java
GovernmentPosition envoy = new GovernmentPosition(
        "trade_envoy",
        "贸易特使",
        2,
        Set.of(GovernmentPositionRegistry.CAPABILITY_DIPLOMATIC_LETTER)
);
boolean registered = positions.register(this, envoy);
```

职位 ID 仅接受 2 至 48 位小写字母、数字和下划线；ID 会转为小写。显示名称不能为空，默认席位数至少为 1。能力标识会转为小写。ID 必须全局唯一，不能覆盖 WDER 内置职位。仅最初注册该职位的插件可以注销它；提供者插件禁用时，职位定义会自动注销。

WDER 会在插件启用完成后核对国家职位名册。任何无法解析的职位定义会从名册中删除；原成员不再担任该职位并视为平民。职位提供者插件禁用时也会进行相同清理。

扩展职位的席位上限可在对应政体文件的 `positions.<职位ID>` 中配置，例如 `config/political/governments/democracy.yml`。未配置时使用职位定义中的 `defaultMaximum`。职位定义注销或提供者插件禁用后，无法识别的职位成员会从国家名册中移除；以后重新注册该 ID 时需要重新任命成员。

国家职位的任命规则由当前政体决定：独裁制和君主议会制直接任命；其他政体通过 `/wde nation <国家> appointposition <职位> <玩家>` 提名，并使用 `/wde nation <国家> voteposition <职位> <yes|no>` 由当前政体的合格选民投票。赞成票达到合格选民的绝对多数后候选人当选；选举时长使用 `nationElectionDurationDays`。每个职位独立投票，同一玩家可以同时担任多个不同职位。

内置职位的定义和权限分别保存在 `config/political/positions/<职位ID>.yml`，每个职位一个文件。`permissions` 列表填写 Bukkit 权限节点；任职玩家会通过 `PermissionAttachment` 获得这些节点，撤职或身份失效后自动回收。修改后执行 `/wde reload` 生效。席位仍由 `config/political/nation.yml` 按政体配置，不受职位文件影响。例如：

```yaml
id: diplomat
displayName: 外交官
defaultMaximum: 1
permissions:
  - wde.nation.diplomacy.letter
```

## 内置职位

| 职位 ID | 职称 | 权限节点 |
| --- | --- | --- |
| `diplomat` | 外交官 | `wde.nation.diplomacy.letter` |
| `parliamentarian` | 议员 | `wde.nation.parliament.vote` |
| `marshal` | 元帅 | `wde.nation.marshal.teleport` |
| `regent` | 摄政 | `wde.nation.executive` 与文件中列出的其他管理节点；不含领袖更替节点 |
| `treasurer` | 财务总管 | `wde.nation.treasury.withdraw` |
| `state_minister` | 国教大臣 | `wde.nation.religion.manage` |
| `chronicler` | 史官 | `wde.nation.history.custom` |

外交官权限节点允许发布外交致函。元帅可以使用国家征召兵及从属国统帅传送命令。财务总管可从国家金库支取主货币。国教大臣可以修改国家文化/国教。史官可以使用国家命令新增、修改自定义史书条目；系统生成事件不可修改。议员的权限节点用于参加君主议会制下的国家军队统帅表决。`wde.nation.executive` 会继承其他已注册职位权限节点，但不会隐式授予领袖更替或政体更换节点；内置摄政还会在自己的职位文件中显式列出权限。涉及投票的操作仍遵循当前政体规则。

国家领袖（WDER 政府领袖或 Towny 国王）会获得全部已注册职位权限节点。职位成员必须仍是该国居民才能使用职位权限或参与议会投票。`CAPABILITY_*` 常量仍可用于 `hasCapability`，并会映射到对应 Bukkit 权限节点。

扩展可以直接通过 `Player#hasPermission` 检查由职位分配的 Bukkit 权限节点。`GovernmentPositionRegistry#hasCapability` 仍支持旧能力标识，且会检查玩家在目标国家担任的职位，避免同名权限跨国家生效。

## 成员查询与任免

```java
List<String> ministers = positions.getMembers("Example", "trade_envoy");
int seats = positions.getMaximumMembers("Example", "trade_envoy");
boolean appointed = positions.hasPosition("Example", player.getName(), "trade_envoy");
boolean canSendLetters = positions.hasCapability(
        "Example", player.getName(), GovernmentPositionRegistry.CAPABILITY_DIPLOMATIC_LETTER);

positions.appoint("Example", "trade_envoy", player.getName());
positions.dismiss("Example", "trade_envoy", player.getName());
```

`appoint` 仅接受当前属于该国的 Towny 居民，并检查职位席位上限；独裁制和君主议会制可直接任命，其他政体会拒绝直接任命，避免绕过职位选举。`dismiss` 返回是否成功。该 API 面向可信的服务端扩展，任免 API 本身不判断发起调用的游戏玩家权限。扩展若提供玩家可操作的任免入口，必须自行验证管理权限。

君主议会制 ID 为 `MONARCHIC_PARLIAMENT`。默认要求至少 3 名议员；最大席位按全国 Towny 居民数乘 `government.parliament.maximumPopulationRatio` 后向上取整，并且不会低于最低议员人数。默认占比为 `0.2`。切换政体前必须先任命足够议员；撤职后也不能低于最低人数。议员可投票选举军队统帅，不能通过普通国家选举指令替换终身制国家领袖。

## 能力扩展

扩展职位可在 `permissions` 中配置自定义权限节点，并通过 Bukkit `Player#hasPermission` 查询。复用内置节点时，该职位成员也会通过相应的 WDER 权限入口校验：

```java
GovernmentPosition archivist = new GovernmentPosition(
        "royal_archivist", "王室档案官", 1, Set.of("wde.archive.export"));
positions.register(this, archivist);

if (player.hasPermission("wde.archive.export")) {
    // 执行扩展插件自己的档案导出操作。
}
```

国家职位名册保存于国家数据的 `GovernmentPositions` 字段，旧存档缺少该字段时会按空名册读取。职位名册使用玩家名称保存，不提供 UUID 绑定、任命历史或职位任期机制。

## 当前边界

- 国家职位扩展仅覆盖 WDER 国家治理，不会修改 Towny 自身的国王或权限组。
- `wde.nation.parliament.vote` 当前接入国家军队统帅投票；它不会自动扩展国家集团战争表决、和约审核或其他插件的投票系统。
- 国家金库与 Vault 玩家钱包之间没有跨系统原子事务。钱包入账失败时会尝试退回国家金库，并记录无法退款的严重错误供管理员核对。
- 国家史书需要在 `config/political/nation.yml` 启用 `history.enabled`。自定义史书命令只允许修改标记为自定义的条目。
- 外部扩展应在服务不可用或职位未注册时停止对应功能，避免将 WDER 作为硬依赖。
