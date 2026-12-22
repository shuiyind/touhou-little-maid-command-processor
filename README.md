# Maid Command Processor - 女仆指令处理器

[![License](https://img.shields.io/badge/license-LGPL--2.1-green)](LICENSE)
[![Java](https://img.shields.io/badge/Java-21-blue)](https://adoptium.net/)
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1.249-orange)](https://neoforged.net/)
[![Minecraft](https://img.shields.io/badge/MC-1.21.1-brightgreen)](https://minecraft.net/)

车万女仆（Touhou Little Maid）的附属模组：通过女仆的 AI 工具系统理解玩家的自然语言愿望，执行 Minecraft 指令，并把真实结果反馈给玩家。

> 本模组不包含大语言模型、API Key 或 TTS 服务。请先按车万女仆的说明配置可用的 LLM 站点；语音输出复用女仆自身配置的 TTS。

## 当前能力

- **AI 工具**：向车万女仆的 AI 对话注册 5 个工具。
- **指令执行**：单条指令、分号分隔的批量指令，以及对女仆主人权限的检查。
- **物品检查**：从当前游戏注册表确认物品或附魔是否真实存在。
- **效果施加**：按现实时间秒数构建并执行 `/effect give`。
- **权限管理**：查询、授予、设置和撤销四级权限，支持离线保存。
- **结果反馈**：以 Minecraft 返回的执行结果为准，成功才显示成功；失败和错误有独立提示；可在配置中调整文字模板与反馈间隔。
- **语音输出（可选）**：默认关闭。开启后，指令反馈会同时进入女仆聊天气泡，并请求能看到该女仆的客户端用女仆自己的 TTS 站点朗读；没有可用 TTS 时保留气泡。

**尚未实现**：语音输入（STT）、自动拆解复杂多步任务、指令撤销/回滚。一次让女仆调用 `batch_command` 只是执行模型给出的若干条指令，不是自动任务规划器。

## 环境要求

| 项目 | 要求 |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.249 或兼容的 21.1.x |
| Java | 21 |
| 车万女仆 | 1.5.3+（必需依赖，模组 ID：`touhou_little_maid`） |

## 安装与使用

1. 将车万女仆和本模组的发布 jar 放入同一 `mods` 目录。
2. 启动游戏，按车万女仆的说明配置 AI 聊天与 LLM 站点。
3. 在女仆 AI 对话中用自然语言提出请求，例如：
   - “把天气变成晴天” → `weather clear`
   - “给我力量 III，持续 1 分钟” → `effect give @s minecraft:strength 60 2 false`
   - “查看我的权限”
4. 需要语音时，在女仆 AI 设置中为该女仆启用 TTS，再把本模组的 `voice.enableVoiceOutput` 改为 `true`。

工具是否被调用由车万女仆的 LLM 决定；LLM 不可用或工具未启用时，本模组不会自行解析自然语言。

## AI 工具

| 工具 ID | 作用 | 说明 |
|---|---|---|
| `minecraft_command` | 执行单条指令 | 使用 Minecraft 1.21.1 指令语法；物品数据使用物品组件，不使用旧版 `{}` NBT 写法 |
| `batch_command` | 执行多条指令 | 模型用分号 `;` 分隔指令；逐条检查权限并汇总成功数量 |
| `manage_permission` | 权限管理 | `check` / `grant` / `revoke` / `set`；规则见下文 |
| `check_item` | 检查物品或附魔 | 查询服务端真实注册表；静态兼容清单不再被当作“已安装”的证据 |
| `apply_effect` | 施加效果 | 目标可以是选择器或玩家名；持续时间直接按秒传入，最长 1,000,000 秒 |

工具通过车万女仆官方的 `@LittleMaidExtension` / `ILittleMaid#registerAITool(ToolRegister)` 扩展点注册，不直接修改它的工具表。

## 权限

默认 `permission.requirePermission = true`，权限等级保存在 `config/maid_command_processor_permissions.json`。

| 等级 | 可执行的指令根 |
|---|---|
| `NONE`（0） | 无 |
| `BASIC`（1） | `weather`、`time`、`tp`、`kill`、`give` |
| `ADVANCED`（2） | BASIC 的全部指令，以及 `op`、`deop`、`gamemode`、`gamerule`、`fill`、`replaceitem`、`tag`、`title`、`bossbar`、`summon`、`setblock`、`scoreboard`、`effect`、`clone` |
| `ADMIN`（3） | 任意已注册指令（内部 `maidcmd` 除外） |

补充规则：

- 除显式权限记录外，单人存档的主人以及原版权限等级 ≥ 3 的 OP 自动视为 `ADMIN`，这样专用服务器始终有人可以发放第一份权限。
- `execute` **不**对 BASIC/ADVANCED 开放：它的 `run` 子命令可以嵌套任意指令，因此只允许 `ADMIN`。
- 危险指令按配置前缀匹配，默认最低需要 `ADVANCED`。默认的 `/kill @a` 只拦截以它开头的写法，不会再把所有 `kill` 都升级为危险指令。
- `permission.requirePermission = false` 会关闭本模组的女仆指令分级与危险前缀检查，但不会绕过 Minecraft 自身的指令权限，也不会允许 AI 调用内部 `maidcmd`。指令最终以主人自己的命令源执行，本模组不会提权：不是 OP 的玩家即使被授予 `ADVANCED`，Minecraft 仍可能拒绝 `op`、`gamemode` 等要求原版权限的指令。
- `command_compatibility.allowVanillaCommands` 是保留旧键名的总开关：设为 `false` 会禁止所有经女仆执行的单条/批量指令（包括模组指令），即使权限为 `ADMIN` 或关闭了权限验证；升级不会把旧的 `false` 静默变回启用。
- 权限分级是女仆工具调用层的策略，不是完整的安全沙箱。`give`、`op`、`setblock` 等本身就是高权限游戏能力，只应向信任的玩家授予相应等级。

权限工具规则：

- `ADMIN`：可以给其他在线玩家授予、设置或撤销权限；不能通过工具撤销或降低自己的等级，避免把唯一的权限管理入口锁死。
- `ADVANCED`：只能把 `BASIC` 玩家撤销为 `NONE`，不能升级或设置别人。
- 任意玩家都可以查看自己的权限；`ADMIN` 可以查看其他在线玩家。

## 游戏内管理指令

```text
/maidcmd exec <command>   # 原始执行入口，仅模组 ADMIN 或服务端控制台可用
/maidcmd check            # 查看自己的权限
/maidcmd list             # 查看 BASIC/ADVANCED 指令根
```

`/maidcmd exec` 是管理员排障入口，会绕过女仆的分级白名单，因此不进入 AI 工具；原始指令自身仍受 Minecraft 的权限约束。

## 配置

配置文件：`config/maid_command_processor-common.toml`。实际生效的配置如下：

```toml
[permission]
requirePermission = true

[command_compatibility]
allowVanillaCommands = true  # 兼容旧版：false 会禁止所有女仆 AI 指令

[dangerous_commands]
dangerousCommands = ["/kill @a", "/op @a", "/deop @a", "/ban", "/pardon", "/gamemode 3", "/gamemode 0", "/difficulty hard", "/difficulty easy", "/gamerule doDayNightCycle false", "/gamerule keepInventory true"]
minPermissionForDangerous = 2

[responses]
successResponse = "✅ %s"
failureResponse = "❌ %s"
errorResponse = "⚠️ Error: %s"
cooldownResponse = "⏳ 指令冷却中，请稍候"
noPermissionResponse = "🔒 你没有权限使用此指令"

[chat]
chatResponseCooldown = 500   # 同一女仆两条反馈之间的最短毫秒数

[voice]
enableVoiceOutput = false
```

旧 README 中的 `whitelistPlayers`、`adminPlayers`、`command_execution.*`、`batchThreshold`、`commandCooldown` 从未实现。`allowMaidModCommands`、`enableChatResponse`、`voiceOutputLanguage` 没有实际效果，已移除。`allowVanillaCommands` 实际是旧版的总开关（名称虽带 Vanilla，但 `false` 会禁止所有女仆指令），v1.3.0 保留原键名和禁用行为，已有配置里的 `false` 不会因升级而恢复执行；旧文件中其他残留键会被忽略。语音模型和语言由女仆自己的 TTS 配置决定。

## 执行结果与反馈

- 执行前会解析并校验指令；不合法指令不消耗冷却。
- 执行前还会确认解析结果中存在可执行指令；不完整的参数不会误当成成功，也不消耗冷却。
- 执行时向 Minecraft 的 `CommandSourceStack` 链入 `CommandResultCallback`，以回调的 `success` 布尔值为准；`result` 数字只作诊断记录，不用来判成败（不同指令会返回 0 或负数）。
- 语法错误、参数无法解析显示为错误；回调失败（例如没有匹配实体）显示为失败。
- 同一玩家对同一指令有 3 秒去重窗口，同一女仆有 1 秒指令冷却。延迟的反馈按 `chat.chatResponseCooldown` 限流，队列有上限。
- 语音输出默认关闭；关闭时不发气泡也不播放语音。开启后气泡是 TTS 不可用时的兜底。

## 构建与测试

```bash
# Windows
gradlew.bat build
gradlew.bat test

# Linux/macOS
./gradlew build
./gradlew test
```

构建需要联网从 Curse Maven 解析车万女仆 1.5.3 依赖。`build` 会运行 JUnit 测试，覆盖权限矩阵、危险指令匹配、命令根白名单和效果指令构建。测试结果位于 `build/reports/tests/test/`，模组 jar 位于 `build/libs/`。

### 代码入口

- `src/main/java/com/maidcommandprocessor/MaidCommandProcessor.java`：模组生命周期入口。
- `src/main/java/com/maidcommandprocessor/integration/LittleMaidAiExtension.java`：车万女仆官方工具扩展入口。
- `src/main/java/com/maidcommandprocessor/handler/CommandPolicy.java`：无 Minecraft 运行时依赖的指令权限规则。
- `src/main/java/com/maidcommandprocessor/handler/CommandExecutorModule.java`：命令验证、执行和结果捕获。
- `src/main/java/com/maidcommandprocessor/handler/PermissionModule.java`：权限持久化与玩家等级。
- `src/main/java/com/maidcommandprocessor/feedback/MaidFeedbackSystem.java`：反馈队列与投递。
- `src/main/java/com/maidcommandprocessor/client/VoiceSpeakClientHandler.java`：客户端 TTS 播放。

## 验证边界

自动化测试验证纯规则与效果指令构建；完整构建验证打包和依赖元数据。真实 LLM 对话、游戏内指令效果和 TTS 播放仍取决于实际客户端、LLM 配置与 TTS 站点，发布前应在目标游戏实例中按上述示例实测。

## 更新日志

完整版本记录见 [CHANGELOG.md](CHANGELOG.md)，由 release-please 根据提交维护。

## 许可证

[LGPL-2.1](LICENSE)
