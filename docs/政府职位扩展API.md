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

扩展职位的席位上限可在 `config/political/nation.yml` 按政体覆盖，路径为 `government.positions.<政体小写名>.<职位ID>`。未配置时使用职位定义中的 `defaultMaximum`。职位定义注销或提供者插件禁用后，无法识别的职位成员会从国家名册中移除；以后重新注册该 ID 时需要重新任命成员。

## 内置职位

| 职位 ID | 职称 | 能力 |
| --- | --- | --- |
| `diplomat` | 外交官 | `diplomatic_letter` |
| `parliamentarian` | 议员 | `parliament_vote` |
| `marshal` | 元帅 | `marshal_teleport` |
| `regent` | 摄政 | 暂无内置能力 |
| `treasurer` | 财务总管 | `treasury_withdraw` |
| `state_minister` | 国教大臣 | `state_religion` |
| `chronicler` | 史官 | `custom_history` |

外交官能力允许发布外交致函。元帅可以使用国家征召兵及从属国统帅传送命令。财务总管可从国家金库支取主货币。国教大臣可以修改国家文化/国教。史官可以使用国家命令新增、修改自定义史书条目；系统生成事件不可修改。议员的能力用于参加君主议会制下的国家军队统帅表决。摄政当前仅作为可分配职位提供，未自动授予领袖权限。

国家领袖（WDER 政府领袖或 Towny 国王）在能力校验中始终视为拥有全部能力。职位成员必须仍是该国居民才能使用能力或参与议会投票。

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

`appoint` 仅接受当前属于该国的 Towny 居民，并检查职位席位上限；`dismiss` 返回是否成功。该 API 面向可信的服务端扩展，任免 API 本身不判断发起调用的游戏玩家权限。扩展若提供玩家可操作的任免入口，必须自行验证管理权限。

君主议会制 ID 为 `MONARCHIC_PARLIAMENT`。默认要求至少 3 名议员；最大席位按全国 Towny 居民数乘 `government.parliament.maximumPopulationRatio` 后向上取整，并且不会低于最低议员人数。默认占比为 `0.2`。切换政体前必须先任命足够议员；撤职后也不能低于最低人数。议员可投票选举军队统帅，不能通过普通国家选举指令替换终身制国家领袖。

## 能力扩展

扩展职位可复用内置能力，使该职位成员通过相应的 WDER 权限入口校验。自定义能力仅作为可查询的标识，不会自动生成新的游戏行为：

```java
GovernmentPosition archivist = new GovernmentPosition(
        "royal_archivist", "王室档案官", 1, Set.of("archive_export"));
positions.register(this, archivist);

if (positions.hasCapability("Example", player.getName(), "archive_export")) {
    // 执行扩展插件自己的档案导出操作。
}
```

国家职位名册保存于国家数据的 `GovernmentPositions` 字段，旧存档缺少该字段时会按空名册读取。职位名册使用玩家名称保存，不提供 UUID 绑定、任命历史或职位任期机制。

## 当前边界

- 国家职位扩展仅覆盖 WDER 国家治理，不会修改 Towny 自身的国王或权限组。
- `parliament_vote` 当前接入国家军队统帅投票；它不会自动扩展国家集团战争表决、和约审核或其他插件的投票系统。
- 国家金库与 Vault 玩家钱包之间没有跨系统原子事务。钱包入账失败时会尝试退回国家金库，并记录无法退款的严重错误供管理员核对。
- 国家史书需要在 `config/political/nation.yml` 启用 `history.enabled`。自定义史书命令只允许修改标记为自定义的条目。
- 外部扩展应在服务不可用或职位未注册时停止对应功能，避免将 WDER 作为硬依赖。
