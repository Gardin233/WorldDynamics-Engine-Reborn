# 背景系统扩展 API

背景服务位于 `com.thatguycy.worlddynamicsengine.api.background`，通过 Bukkit `ServicesManager` 发布。内置 `BackgroundManager` 与 `BackgroundMenu` 分别实现 `BackgroundSystem` 和 `BackgroundEditor`，继续提供默认行为。

## 覆写背景系统

```java
BackgroundSystem backgrounds = getServer().getServicesManager()
        .load(BackgroundSystem.class);
if (backgrounds == null) {
    getLogger().warning("WDER background service is unavailable.");
    return;
}

getServer().getServicesManager().register(
        BackgroundSystem.class,
        myBackgroundSystem,
        this,
        ServicePriority.High);
```

WDER 默认以 `ServicePriority.Normal` 注册内置实现；较高优先级的外部实现会被命令、菜单、登录奖励、强制选择和移动限制等内置入口采用。外部实现应覆盖接口中的定义查询、阶段选择、奖励状态和补发方法，并在 `reload()` 中重新读取自己的配置。服务由注册插件停用时，Bukkit 会移除该服务，WDER 将回退到内置实现。

数据契约复用 `RoleBackgroundDefinition` 与 `RoleBackgroundStage`。每个 `skillPoints` 是技能 ID 到正向等级增量的映射；内置系统要求每阶段分配总和为 5。自定义系统可用 `getAvailableSkills()` 暴露其他插件的职业/技能清单，并在 `applySelection()` 与 `applyPendingBonuses()` 中自行接入奖励后端。居民的童年、成年选择快照保存在 WDER `WDEresident` 数据中。

`BackgroundSystem.SelectionResult` 描述选择是否生效、奖励是否待补发及下一阶段。强制选择模式通过 `needsImmediateSelection()`、`shouldLockMovement()` 与 `promptSelectionIfNeeded()` 暴露给 WDER 的登录和移动流程。

## 覆写背景编辑器

```java
BackgroundEditor editor = getServer().getServicesManager()
        .load(BackgroundEditor.class);
if (editor != null) {
    getServer().getServicesManager().register(
            BackgroundEditor.class,
            myBackgroundEditor,
            this,
            ServicePriority.High);
}
```

`BackgroundEditor` 提供根页面、阶段列表、背景确认页和社区背景管理员编辑入口。外部编辑器可自行渲染界面，并通过 `BackgroundSystem` 校验和提交选择，或接入其他职业、技能及奖励插件。未实现的 `openStage`/`openConfirmation` 默认回退到根页面；不提供社区编辑时管理员编辑方法应返回 `false`。

```java
final class CustomBackgroundEditor implements BackgroundEditor {
    private final Plugin plugin;

    CustomBackgroundEditor(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void open(Player player) {
        openStage(player, RoleBackgroundStage.CHILDHOOD);
    }

    @Override
    public void openStage(Player player, RoleBackgroundStage stage) {
        BackgroundSystem backgrounds = plugin.getServer().getServicesManager()
                .load(BackgroundSystem.class);
        if (backgrounds == null || !backgrounds.isEnabled()) return;
        // 在这里渲染自定义界面，并从 backgrounds.getDefinitions(stage) 加载选项。
    }

    @Override
    public boolean openCommunityBackgroundAdminEditor(Player player, String backgroundId) {
        return false;
    }
}
```

内置 `/wde background` 命令及管理菜单会动态查询当前注册的背景编辑器与系统服务。第三方实现停用后，内置服务自动恢复。

## 其他集成点

- `BackgroundSystem.getAvailableSkills()` 可将非 AuraSkills 职业/技能呈现给编辑器。
- `hasRegisteredSkills()` 可验证技能分配是否对应当前奖励后端中的有效技能。
- `findBlockedBackgroundWord()` 可复用内置敏感词筛选。
- `resolveText()` 与 `resolveLore()` 可复用 PlaceholderAPI 和玩家名称占位符解析。
- `updateCommunityBackground()` 与 `createCommunityBackground()` 是内置 YAML 实现的写入接口；外部系统可实现自己的持久化策略。

## 兼容边界

- `WorldDynamicsEngine.getBackgroundManager()` 仍返回内置实现，供现有扩展兼容；新扩展应使用 `BackgroundSystem` 服务或 `getBackgroundSystem()`，以便尊重外部覆写。
- 接口使用 Paper 玩家对象及 WDER 背景模型，不能脱离 Bukkit/Towny 服务端环境单独运行。
- 背景选择记录保存在 WDER 居民数据中。外部奖励后端应自行保证幂等，避免重载或补发时重复授予奖励。
