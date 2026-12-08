# 疾病行为 API 使用说明

WDE 提供疾病行为注册服务，允许扩展插件按疾病阶段添加自定义行为，并在玩家痊愈时执行清理逻辑。API 包：

```text
com.thatguycy.worlddynamicsengine.api.health
```

## 获取注册服务

外部插件应将 WDE 作为 `provided` 依赖，并在 `plugin.yml` 声明依赖，保证 API 服务已注册：

```yaml
depend: [WorldDynamicsEngine-Reborn]
```

通过 Bukkit `ServicesManager` 获取注册表：

```java
DiseaseBehaviorRegistry registry =
        getServer().getServicesManager().load(DiseaseBehaviorRegistry.class);
```

如果 WDE 未启用，注册表可能为 `null`。

## 注册行为

每个插件对同一个疾病最多注册一个行为。`onUpdate` 在玩家在线且患有该疾病时每秒调用一次；可通过 `stageId()` 判断当前阶段。行为回调在服务器主线程执行，应保持轻量。

```java
import com.thatguycy.worlddynamicsengine.api.health.DiseaseBehavior;
import com.thatguycy.worlddynamicsengine.api.health.DiseaseBehaviorRegistry;
import com.thatguycy.worlddynamicsengine.api.health.DiseaseContext;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExampleDiseasePlugin extends JavaPlugin {
    private DiseaseBehaviorRegistry registry;

    @Override
    public void onEnable() {
        registry = getServer().getServicesManager().load(DiseaseBehaviorRegistry.class);
        if (registry == null) return;

        registry.registerBehavior(this, "malaria", new DiseaseBehavior() {
            @Override
            public void onUpdate(DiseaseContext context) {
                if ("critical".equals(context.stageId()) && context.player() != null) {
                    context.player().sendActionBar("Malaria is critical.");
                }
            }

            @Override
            public void onCure(DiseaseContext context) {
                if (context.player() != null) {
                    context.player().sendMessage("You recovered from malaria.");
                }
            }
        });
    }

    @Override
    public void onDisable() {
        if (registry != null) {
            registry.unregisterBehavior(this, "malaria");
        }
    }
}
```

`DiseaseContext` 提供玩家 UUID、在线玩家对象、疾病 ID、严重度、免疫值、治疗效率和阶段 ID。治疗效率可以大于 `100%`。自动痊愈及管理员移除疾病都会触发 `onCure`；如果痊愈发生时玩家离线，回调仍会执行，但 `context.player()` 为 `null`。扩展插件停用时，其注册行为会自动注销。

疟疾自带的药水效果由 `config/health/diseases/malaria.yml` 的阶段 `effects` 配置控制。更高阶段会累计前序阶段效果；API 行为是在配置效果之外执行的扩展回调。
