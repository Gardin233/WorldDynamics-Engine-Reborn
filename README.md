# WorldDynamicsEngine:Reborn

![WDER icon](icon.png)

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
![GitHub stars](https://img.shields.io/github/stars/Gardin233/WorldDynamics-Engine-Reborn)

**万邦演进引擎：重生（WDER）** 是面向 Paper 与 Towny 服务器的治理扩展，为城镇、国家和国家集团提供政治制度、外交关系、战争记录与战后规则。项目从 [WorldDynamics-Engine v0.2.1](https://github.com/stoleyourharvs/WorldDynamics-Engine/releases/tag/v0.2.1) 演进；Towny 仍负责城镇、国家、居民和领土等基础对象。

## 功能概览

- 城镇与国家治理：政体、职位、选举、税务扩展和征召兵；包含君主议会制及可扩展的国家政体、政府职位 API。
- 国家集团与主权关系：贸易联盟、军事同盟、意识形态联盟、分级附庸、贡税、卫戍与独立规则。
- 外交与战争：外交关系和信件、战争理由、战争账本、计分、战争目标、停战与可执行和约。
- 文化与玩家发展：文化/教会治理、模因与戒律、心情效果、仪式、史书，以及可扩展的童年和成年两阶段背景。
- 城镇随机事件：劫掠、丧尸围城、难民、闪电风暴、商队、古怪村民、下界入侵、狂躁动物、流浪家畜、幻翼迁徙及随机文本任务。
- 可选集成：AuraSkills、CraftEngine、RealisticSeasons 和 PlaceholderAPI；另含旅馆床位费、额外死亡掉落等玩法模块。

功能会受配置开关、Towny 状态、玩家身份、经济服务和世界条件影响。配置中存在模因、戒律或事件定义，不代表每项定义都绑定了独立游戏效果。具体边界见[局限性与兼容边界](docs/项目局限性与兼容边界.md)。

## 运行要求

- Java 21
- Paper 1.21.11（当前构建目标）
- Towny
- 能通过 Vault Economy 服务接口取得的经济服务提供者

AuraSkills、CraftEngine、RealisticSeasons 和 PlaceholderAPI 是可选集成。多币种能力取决于实际经济提供者；仅配置币种或汇率不会让不支持该币种的提供者自动获得多币种功能。Towny 与经济提供者的运行版本应与目标 Paper 版本兼容。

## 安装

1. 从[项目 Releases](https://github.com/Gardin233/WorldDynamics-Engine-Reborn/releases) 下载插件 JAR，并放入服务器的 `plugins/` 目录。
2. 安装 Towny 和 Vault 兼容的经济插件。
3. 使用 Java 21 启动 Paper，检查 WDER 的依赖和存储初始化日志。
4. 首次启动后检查 `plugins/WorldDynamicsEngine-Reborn/` 下的配置，并在测试服验证权限、货币、战争与 Towny 联动。

默认使用 SQLite。MySQL 数据库需要预先创建；切换全局存储后端或连接参数需要完整重启。升级前请备份数据库及 `history/` 目录。

## 常用命令

```text
/wde                 主菜单与帮助
/wde nation          国家治理
/wde town            城镇治理
/wde org             国家集团
/wde war             战争菜单
/wde ideology        文化与信仰
/wde background      角色背景
/wde tasks           暂存的随机文本任务
```

GUI 是常用命令的图形入口，并不包含所有管理操作。后端会重新检查权限、游戏身份、职位、业务状态、目标和费用。管理员可使用 `/wde admin event trigger <eventId> <town> [onlinePlayer]` 强制触发事件，或使用 `/wde admin event close <eventId|all> <town> confirm` 关闭事件；详见[权限与管理员指令](docs/权限组与管理员指令.md)。

## 已知局限

- WDER 是 Towny 扩展，不替代 Towny 的建镇、建国、领土保护和原生权限，也不提供完整的战区/围城模拟。
- 战争分数用于战争状态与和约规则，不代表自动胜负。只有满足对应战争目标和规则时，系统才会开放特定强制和约；多方联盟战争不支持该强制兑现路径。
- 文化配置包含定义、展示和实际行为等不同层次；未被行为处理器接入的定义不会自动产生效果。
- Towny、经济服务、数据库和文件系统之间没有共同事务。跨系统操作失败或服务器异常后，可能需要结合日志、持久化状态与备份核对结果。
- 随机事件受在线居民、财富门槛、可用生成空间和安全落点影响；没有有效位置时事件可能不会启动。任务和持续事件也并非全部跨重启保存。
- 当前构建目标不等于对其他 Paper/Towny/经济插件版本或插件组合的兼容保证；与其他战争、经济或保护插件并用前应在测试服回归。

更完整的范围、存储与 API 边界见 [WDER Wiki](docs/README.md) 和[局限性与兼容边界](docs/项目局限性与兼容边界.md)。

## 项目与构建

- [本项目源码与问题跟踪](https://github.com/Gardin233/WorldDynamics-Engine-Reborn)
- [插件发布](https://github.com/Gardin233/WorldDynamics-Engine-Reborn/releases)
- [上游项目](https://github.com/stoleyourharvs/WorldDynamics-Engine)

使用 Java 21 和 Maven 构建：

```powershell
mvn package
```

项目使用 [GNU GPL v3](LICENSE.txt) 许可证。
