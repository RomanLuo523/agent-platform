package cn.aip.agent.tool;

import cn.aip.sandbox.*;
import cn.aip.sandbox.impl.docker.DockerSandboxClient;
import cn.aip.sandbox.impl.docker.DockerSandboxClientOptions;
import cn.aip.sandbox.snapshot.SandboxSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 沙箱工具 — 将沙箱暴露为 Spring AI Alibaba Agent 可调用的 Tool。
 *
 * <p>Agent 推理时可以通过此工具在隔离的 Docker 容器中执行代码/Shell 命令。
 *
 * <h3>声明式描述（给 LLM 看）</h3>
 * <pre>
 * 名称: sandbox_exec
 * 描述: 在安全的 Docker 沙箱中执行代码或 Shell 命令。支持 Python、Shell、Node.js。
 *       每次调用创建独立沙箱，执行完成后自动销毁。
 *       不要在一次调用中执行太多操作，每个步骤最好单独调用。
 * 参数:
 *   - code: 要执行的代码或命令
 *   - language: python | shell | javascript
 *   - timeout: 超时秒数（默认 30）
 * </pre>
 */
public class SandboxTool {

    private static final Logger log = LoggerFactory.getLogger(SandboxTool.class);

    private final DockerSandboxClient client;
    private final SandboxManager manager;
    private final DockerSandboxClientOptions options;

    public SandboxTool(DockerSandboxClient client, SandboxManager manager,
                       DockerSandboxClientOptions options) {
        this.client = client;
        this.manager = manager;
        this.options = options != null ? options : DockerSandboxClientOptions.pythonSandbox();
    }

    /**
     * Agent 调用的入口。返回执行结果文本。
     */
    public String execute(String code, String language, int timeout) throws Exception {
        // 按语言选择镜像
        DockerSandboxClientOptions opts = switch (language != null ? language.toLowerCase() : "python") {
            case "python" -> DockerSandboxClientOptions.pythonSandbox();
            case "shell" -> DockerSandboxClientOptions.shellSandbox();
            case "javascript" -> new DockerSandboxClientOptions()
                    .setImage("node:20-slim")
                    .setMemorySizeBytes(256L * 1024 * 1024)
                    .setNetwork("none");
            default -> options;
        };

        WorkspaceSpec workspace = new WorkspaceSpec("/workspace");

        SandboxAcquireResult result = null;
        try {
            result = manager.acquire(null, workspace, sessionId -> SandboxSnapshot.noop(), opts, null);
            Sandbox sandbox = result.getSandbox();
            sandbox.start();

            ExecResult execResult = sandbox.exec(code, timeout > 0 ? timeout : 30);

            log.info("[sandbox-tool] Executed {} code, exit={}, outputLen={}",
                    language, execResult.getExitCode(), execResult.getStdout().length());

            if (execResult.ok()) {
                return execResult.getStdout();
            }
            return "Error (exit=" + execResult.getExitCode() + "):\n" + execResult.getStderr();
        } finally {
            if (result != null) {
                manager.release(result);
                result.close();
            }
        }
    }
}