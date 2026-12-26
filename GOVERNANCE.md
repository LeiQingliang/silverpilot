# Governance

SilverPilot 当前采用单维护者治理，项目维护者为 [@LeiQingliang](https://github.com/LeiQingliang)。

## 决策方式

- 小型修复、测试和文档改动通过 Pull Request 评审决定。
- 影响 API、数据库、隐私边界、许可证或架构的改动，应先在 Issue 或 Discussion 形成可查证的决策记录。
- 决策优先级依次为：用户安全与隐私、可验证正确性、向后兼容、可维护性、功能扩展。
- 无法达成一致时，由维护者作出最终决定并记录理由与替代方案。

## 评审与合并

向 `main` 提交变更时，请使用 Pull Request。普通合并需要两位有写权限的评审人批准，其中至少一位是受影响文件的 [代码所有者](.github/CODEOWNERS)。最后一次可评审的推送须由推送人以外的人批准。差异变化后旧批准失效，合并前应就最新提交复核。

作者在 PR 中写明风险、测试和未验证范围。评审人应查看实际差异，核对测试、权限边界、数据迁移和回退方式，在 GitHub 提交 **Approve** 或 **Request changes**。留言、自动扫描和 AI 建议均不能代替独立批准。

目前只有一位拥有写权限的维护者，也是唯一代码所有者。维护者自己的 PR 需要先引入合格的共同维护者并更新责任范围，才能按常规流程通过评审。不得为满足计数使用同一人的其他账号或补造历史记录。变更代码所有者时，以 [GitHub 对基准分支的判定](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/about-code-owners)为准。在同一份 PR 中新添名字不能授权这次评审。

管理员保留紧急处置权限。紧急合并应公开记录必要性、已完成的检查和后续复核安排，涉及未披露漏洞的细节留在私密安全通道。

## 发布与维护

版本遵循语义化版本原则；发布说明必须列出用户影响、迁移步骤、验证证据和已知限制。安全修复可在协调披露期间使用私有 Security Advisory 分支。

`main` 要求线性历史、必需检查、对话解决并禁止强推/删除；`v*` 标签规则禁止更新或删除。正式版本只从当前 `main` 创建，并由不可变 Release、SHA-256 校验和、SBOM 与 Artifact Attestations 提供发布证据。所有远程 Action 固定到完整提交 SHA，仓库级允许列表不接受未审核的第三方 Action。

维护权限会基于持续、可靠且符合行为准则的贡献授予。治理方式随贡献者规模变化时，应通过 PR 更新本文件。

## OpenSSF 自评

[Scorecard](.github/workflows/scorecard.yml) 检查主分支规则及近期合并记录。[SilverPilot 的 Best Practices 项目 #18736](https://www.bestpractices.dev/en/projects/18736/passing) 另行记录[自评标准](https://www.bestpractices.dev/en/criteria/0?details=true)的逐项证据。等级与进度以官方页面为准。

[仓库内的建议答案](.bestpractices.json)对应所在版本的文件。合并后，先在 `main` 核对引用、检查最近的工作流结果，再更新官网。报告回复率须注明时间窗口和统计范围。没有样本时写明原因，不填虚构的比例。主力开发者的安全知识由本人对照[安全评审清单](docs/SECURITY.md#安全评审清单)核实。
