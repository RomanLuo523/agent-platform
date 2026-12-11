package cn.aip.workflow.nodes.executor;

import cn.aip.sandbox.SandboxAcquireResult;
import cn.aip.sandbox.Sandbox;
import cn.aip.sandbox.SandboxManager;
import cn.aip.sandbox.impl.docker.DockerSandboxClient;
import cn.aip.sandbox.impl.docker.DockerSandboxClientOptions;
import cn.aip.sandbox.snapshot.SandboxSnapshot;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 代码执行器 — Docker 沙箱执行（python/shell/javascript），stdout 作为 output。
 */
@Component
@Slf4j
public class CodeNodeExecutor implements NodeExecutor {

    private final SandboxManager sandboxManager;

    public CodeNodeExecutor() {
        this.sandboxManager = new SandboxManager(new DockerSandboxClient());
    }

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String language = String.valueOf(inputs.getOrDefault("language", "python")).toLowerCase();
        String code = String.valueOf(inputs.getOrDefault("code", ""));

        DockerSandboxClientOptions opts = switch (language) {
            case "python" -> DockerSandboxClientOptions.pythonSandbox();
            case "shell" -> DockerSandboxClientOptions.shellSandbox();
            case "javascript" -> new DockerSandboxClientOptions()
                    .setImage("node:20-slim")
                    .setMemorySizeBytes(256L * 1024 * 1024)
                    .setNetwork("none");
            default -> throw new IllegalArgumentException("不支持的代码语言: " + language);
        };

        SandboxAcquireResult result = null;
        try {
            result = sandboxManager.acquire(null, new cn.aip.sandbox.WorkspaceSpec("/workspace"),
                    sessionId -> SandboxSnapshot.noop(), opts, null);
            Sandbox sandbox = result.getSandbox();
            sandbox.start();
            var execResult = sandbox.exec(code, 60);
            if (execResult.ok()) {
                return Map.of("output", execResult.getStdout());
            }
            throw new IllegalStateException("代码执行失败(exit=" + execResult.getExitCode()
                    + "): " + execResult.getStderr());
        } catch (Exception ex) {
            if (ex instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException("代码执行异常: " + ex.getMessage(), ex);
        } finally {
            if (result != null) {
                sandboxManager.release(result);
                result.close();
            }
        }
    }

    @Override
    public NodeType type() {
        return NodeType.CODE;
    }
}
