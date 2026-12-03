# Guild 3.1.1 更新日志

> 配置文件版本：1.4（不变） ｜ 插件版本：3.1.1 ｜ 构建产物：Guild-3.1.1.jar

***

## 【修复】

- **个人设置重启后全部丢失** ： player_settings 表自建库以来只建表、从未读取也从未写入，玩家在 GUI 里关闭的"接收邀请 / 上下线通知"重启即恢复默认。现已接入完整持久化：启动时批量载入内存，开关切换后异步落库（SQLite 用 INSERT OR REPLACE，MySQL 用 ON DUPLICATE KEY UPDATE，两条方言分开绑定参数）
- **关闭邀请接收形同虚设** ： 个人设置里的 allowInvites 只有 toggle 方法返回、邀请流程完全不检查，玩家关掉开关仍会被反复邀请。现 sendInvite 在发邀请前校验目标设置，关闭时直接拒绝（且不会为目标凭空创建设置缓存条目）
- **被拒绝的邀请仍可从"待处理"再次接受** ： 旧版接受邀请时先把邀请从队列移除再校验人数、冷却与事件取消，任一环节失败邀请即永久消失，玩家只能等对方重发。现改为校验全部通过后才移除，失败时邀请保留
- **入会申请审批被取消后申请消失** ： acceptRequest 同样是"先删申请再触发 GuildJoinEvent"，监听器取消事件后申请人需要重新提交。现事件取消时把申请原样放回队列
- **邀请可发给已入会玩家与满员公会** ： sendInvite 只检查了邀请者权限，未检查目标是否已在其他公会、公会是否已满员，白占邀请位并给玩家造成误导。现统一前置校验
- **银行取款失败会吞掉公会资金** ： withdrawFromBank 先从公会银行扣款，再给玩家钱包入账，但入账返回值未判断——Vault/PlayerPoints 异常时钱已从银行扣除却未到账。现入账失败自动把金额退回公会银行并返还每日限额
- **银行每日限额并发下可被突破** ： 每日存取限额是"先读数组再判断，最后才累加"，同一玩家多个入口并发操作时可同时通过校验导致超额。现改为 Map.compute 内一次性"校验+占用"，失败路径显式释放额度
- **公会经验上限并发扣减错乱** ： addExperience 的每日经验/贡献上限判断位于同步块之外，多个异步来源同时加经验时可能重复计算剩余额度。现上限计算、公会经验累加与个人贡献写入统一收敛到公会对象锁内，且贡献只为真实到账的经验计入
- **更新检查在异步线程给玩家发消息** ： UpdateChecker 在异步任务中直接调用 Player#sendMessage，部分服务端会抛异常或产生数据竞争。现自动调度回主线程后再广播
- **升级事件可能从异步线程触发** ： 通过 API 异步加经验触发升级时，GuildLevelUpEvent 会在异步线程派发，第三方监听器若操作玩家极易出错。现非主线程自动切回主线程派发
- **旧数据库存在坏行会导致整库加载中断** ： 公会会长 UUID 或成员 UUID/职位字符串损坏时，UUID.fromString / GuildRole.valueOf 抛出的异常会中断整个加载循环，导致后续公会全部丢失。现逐行容错：跳过损坏记录并打印警告，其余数据正常加载
- **重命名公会的内存索引可能错位** ： renameGuild 用原始输入做索引键，而 Guild#setName 内部会过滤 & 与 § 颜色符号，两者不一致时公会会以"查不到"的键存放，导致后续保存被跳过。现改名入口先统一清洗名称，索引键、成员索引、数据库迁移名与冷却记录全部使用同一字符串
- **插件重载时重复反射初始化货币系统** ： /guild reload 每次 new 一个 GuildCurrency 重新反射 Vault/PlayerPoints，浪费开销且旧实例仍被引用。现改为单实例 reload()，只重建 Vault 绑定
- **PlayerPoints 服务未注册时异常路径不清晰** ： ServicesManager 返回 null 时依赖 NPE 被兜底捕获。现显式判空并按不可用处理
- **GUI 取玩家名依赖已废弃 API 入口** ： 成员列表通过 GuildAPI.getInstance() 间接拿插件实例，API 未初始化时会 NPE。现直接使用 GuildPlugin 单例并判空
- **玩家名缓存无上限** ： 缓存只在每 5 分钟整体清空一次，期间玩家越多条目越多。现超过 8192 条时提前清理

## 【优化】

- **标签查询由 O(n) 降为 O(1)** ： 新增 guildsByTag 二级索引，创建/改名/改标签/解散/加载全路径同步维护；API v1/v2 的 getGuildByTag 不再遍历全部公会
- **公会列表零拷贝视图** ： getGuilds() 原先每次调用都新建 unmodifiableMap 包装对象，高频调用（PAPI、GUI、排行榜）持续产生短命对象。现复用同一个不可变视图
- **等级公式配置缓存** ： ExperienceConfig 在加载时预解析 level-formula 的 base/growth-rate/max-required 与每日上限，升级循环内不再反复做 YAML 键查找（升级判定是经验系统最热的路径）
- **成员上限配置缓存** ： GuildConfig 预缓存 max-level / base-members / members-per-level / max-officers / 默认标签色，Guild#getMaxMembers 与 canAddMember 每次入会、GUI 渲染不再查 YAML
- **重复的每日限额重置分支合并** ： 存/取款两处各写一遍的"跨天清零 + 判断"逻辑合并为 reserveDailyBankUsage / releaseDailyBankUsage 两个方法，减少重复代码与出错面
- **冗余索引读取统一** ： depositToBank / withdrawFromBank / getGuildBalance 等改用 getGuild()（含空值保护），不再各自 toLowerCase 后直查 Map

## 【其他】

- **升级须知** ： 本版本不涉及配置文件变更，config-version 保持 1.4，直接替换 JAR 即可；player_settings 表此前一直为空，升级后玩家第一次切换开关会自动写入，无需迁移脚本
- **兼容性** ： 全部改动保持 Java 8 语法与 Spigot/Paper/Purpur/Folia 兼容，未新增任何硬依赖
- **编译产物** ： mvn package 构建通过，输出 target/Guild-3.1.1.jar
- **版本号更新** ： 插件版本更新至 3.1.1（pom.xml / plugin.yml）；配置文件版本保持 1.4 不变
