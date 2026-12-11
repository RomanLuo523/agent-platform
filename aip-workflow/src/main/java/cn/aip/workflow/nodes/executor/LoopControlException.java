package cn.aip.workflow.nodes.executor;

/**
 * 循环控制流信号（BREAK/CONTINUE）— 在循环体内抛出，由 SubflowRunner
 * 在内嵌块边界捕获并转为标志，循环节点据此终止/跳过本轮。不落库、不外抛。
 */
public sealed class LoopControlException extends RuntimeException {

    protected LoopControlException(String message) {
        super(message, null, false, false);
    }

    /** 终止循环（Coze「终止循环」节点）。 */
    public static final class Break extends LoopControlException {
        public Break() {
            super("break");
        }
    }

    /** 跳过本轮进入下一次循环（Coze「继续循环」节点）。 */
    public static final class Continue extends LoopControlException {
        public Continue() {
            super("continue");
        }
    }
}
