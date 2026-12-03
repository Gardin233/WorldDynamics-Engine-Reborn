# 国家政体扩展 API

第三方 Paper 插件可通过 `NationGovernmentRegistry` 注册额外的国家政体。API 位于 `com.thatguycy.worlddynamicsengine.api.government`，注册服务由 Bukkit `ServicesManager` 提供。

## 获取服务

```java
NationGovernmentRegistry governments = getServer().getServicesManager()
        .load(NationGovernmentRegistry.class);
if (governments == null) {
    getLogger().warning("WDER nation government API is unavailable.");
    return;
}
```

## 注册政体

```java
NationGovernment tradeRepublic = new NationGovernment(
        "TRADE_REPUBLIC",
        "贸易共和国",
        NationGovernment.LeaderSelection.APPROVAL_VOTE,
        NationGovernment.VoterEligibility.POSITION_HOLDERS,
        "trade_councilor"
);
boolean registered = governments.register(this, tradeRepublic);
```

政体 ID 会规范化为大写，限制为 2 至 48 个字母、数字或下划线，且首位必须是字母。显示名称不能为空。已注册 ID 全局唯一，不能覆盖 WDER 内置政体。注册与注销必须在服务端主线程执行。

`POSITION_HOLDERS` 选民规则引用的职位必须先通过 `GovernmentPositionRegistry` 注册。注册与注销必须在服务端主线程执行。可用政体列表直接取自已注册定义；注册成功后即可在 `/wde nation <国家> setgovtype`、管理菜单和管理员命令中选择。

## 可配置规则

领袖选择方式：

| 模式 | 行为 |
| --- | --- |
| `LIFELONG` | 常规指令不允许更换国家领袖。 |
| `DIRECT_APPOINTMENT` | 国家国王可直接任命国家领袖。 |
| `APPROVAL_VOTE` | 国家国王提名国家居民，由该政体定义的选民进行赞成/反对投票。 |
| `SCHEDULED_ELECTION` | 使用 WDER 现有定期选举流程，从下属城镇领袖中产生候选人；领袖更替同时同步 Towny 国王和首都。 |

投票资格：

| 模式 | 选民 |
| --- | --- |
| `ALL_NATION_RESIDENTS` | 国家下属城镇的所有居民。 |
| `TOWN_LEADERS` | 各下属城镇的 WDER 城镇领袖。 |
| `POSITION_HOLDERS` | 具有 `wde.nation.parliament.vote` 节点的指定职位在籍成员，以及国家领袖。 |

`POSITION_HOLDERS` 必须提供 `voterPositionId`，且该职位配置必须分配 `wde.nation.parliament.vote` 节点；其他选民规则会忽略该参数。上述选民规则同时用于政体的国家领袖表决和军队统帅表决。

## 查询与注销

```java
NationGovernment current = governments.getGovernment("TRADE_REPUBLIC");
List<NationGovernment> available = governments.getGovernments();
boolean removed = governments.unregister(this, "TRADE_REPUBLIC");
```

定义是自包含的静态规则，不保存指向扩展回调的引用。政体仍被任何国家采用时，主动注销会返回 `false`；服主应先将这些国家迁移到其他政体。内置政体不可主动注销。

WDER 会在服务器完成插件启用后核对已存国家。如果国家存档中的政体 ID 没有定义，国家会自动恢复为 `DICTATORSHIP`，清除进行中的领袖/统帅选举，并撤销该国全部议员职位。第三方政体提供插件被禁用时，其政体定义会注销；仍使用该政体的国家也会按上述规则恢复。扩展应避免在仍有国家使用时禁用提供者。

## 内置政体定义

WDER 自己也使用相同注册机制描述内置规则：

| 政体 | 领袖选择 | 选民 |
| --- | --- | --- |
| `DICTATORSHIP` | `DIRECT_APPOINTMENT` | `ALL_NATION_RESIDENTS` |
| `DEMOCRACY` | `SCHEDULED_ELECTION` | `ALL_NATION_RESIDENTS` |
| `NOBLE_COUNCIL` | `APPROVAL_VOTE` | `TOWN_LEADERS` |
| `MONARCHIC_PARLIAMENT` | `LIFELONG` | `POSITION_HOLDERS`（`parliamentarian`） |

内置政体配置按文件拆分，路径为 `config/political/governments/<政体ID小写>.yml`，例如 `monarchic_parliament.yml`。文件字段包括 `id`、`displayName`、`leaderSelection`、`voterEligibility`、`voterPositionId` 和 `positions`；职位席位写在 `positions.<职位ID>` 下。议员席位数不在政体文件中配置，仍由 `config/political/nation.yml -> government.parliament` 的最低人数和人口比例决定。通过 Java 注册的第三方政体也可在相同目录放置同名 YAML 文件配置职位席位。

升级时，旧 `nation.yml -> government.positions.<政体小写名>` 中已注册政体的席位值会迁入对应政体文件；迁移完成后旧条目会被清理。全局议员规则、选举周期和选举持续时间继续保留在 `nation.yml`。

## 扩展边界

- 当前注册模型提供上述通用领袖和选民策略，不执行第三方 Java 回调，也不提供自定义候选人筛选器、投票结果计算器或政体专属命令。
- `SCHEDULED_ELECTION` 复用 WDER 镇长候选池和多数/到期结算逻辑；自定义投票权重、否决权和多院制不属于此接口。
- 注册的选民职位必须由有效的政府职位注册服务提供，职位成员离开国家后不再具有选民资格。
- 外部注册定义包含展示文本和规则元数据；政体不需要提供额外的存储对象，也不会改变 Towny 的原生国家对象。
