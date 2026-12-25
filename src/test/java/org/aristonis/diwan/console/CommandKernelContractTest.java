// --- about start ---
// desc: Runs the ConsoleKernel contract kit against the command kernel without built-ins.
// outline: CommandKernelContractTest, kit, kernelFrom, command
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.contracts.testing.ContractCheck;
import org.aristonis.diwan.contracts.testing.console.KernelContract;
import org.aristonis.diwan.contracts.testing.console.KernelFixture;
import org.aristonis.diwan.contracts.testing.console.KitCommand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

// The checks fail runs, which can log to the logger that other tests listen to.
@ResourceLock("org.aristonis.diwan.console.logging")
class CommandKernelContractTest {

    private static final int CHECK_COUNT = 60;
    private static final String LOCALE_CHECK = "kernel.locale.turkishLookup";

    @Test
    void theKernelKeepsEveryRuleOfTheContract() {
        KernelContract kit = kit();

        assertEquals(CHECK_COUNT, kit.checks().size());
        kit.verifyAll();
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void lookupDoesNotFollowTheDefaultLocale() {
        ContractCheck check = kit().checks().stream()
                .filter(one -> one.name().equals(LOCALE_CHECK))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no check " + LOCALE_CHECK));

        check.run();
    }

    private static KernelContract kit() {
        return new KernelContract(CommandKernelContractTest::kernelFrom);
    }

    private static CommandKernel kernelFrom(KernelFixture fixture) {
        CommandKernel.Builder builder = CommandKernel.builder("kit", "1.0");
        fixture.commands().forEach((name, body) ->
                builder.add(command(name, body, fixture.aliases())));
        return builder
                .defaultCommand(fixture.defaultCommand())
                .withoutBuiltIns()
                .atBootstrap(fixture::bootstrapStep)
                .atTerminate(fixture::endStep)
                .build();
    }

    private static Command command(String name, KitCommand body, Map<String, String> aliases) {
        Argument<List<String>> words = Argument.list("words", Values.text());
        CommandSpec spec = CommandSpec.of(name).input(words);
        for (Map.Entry<String, String> alias : aliases.entrySet()) {
            if (alias.getValue().equals(name)) {
                spec = spec.alias(alias.getKey());
            }
        }
        return Command.of(spec, run -> body.run(run.tokens(), run.output(), run.errors()));
    }
}
