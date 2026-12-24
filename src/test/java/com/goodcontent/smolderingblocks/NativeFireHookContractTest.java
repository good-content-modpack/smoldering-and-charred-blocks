package com.goodcontent.smolderingblocks;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Native bytecode target contracts; real scheduled-fire behavior is covered by GameTests. */
class NativeFireHookContractTest {
    private record Call(String owner, String name, String descriptor) {}

    @Test
    void nativeConsumptionHasSingleCallbackBeforeBothDestructiveOutcomes() throws IOException {
        List<Call> calls = calls("net/minecraft/world/level/block/FireBlock", "tryCatchFire",
                "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;ILnet/minecraft/core/Direction;)V");
        int callback = index(calls, "onCaughtFire");
        assertEquals(1, calls.stream().filter(c -> c.name.equals("onCaughtFire")).count());
        assertTrue(index(calls, "getFlammability") < callback, "native fuel lookup precedes interception");
        assertTrue(index(calls, "nextInt") < callback, "native consumption lottery precedes interception");
        assertTrue(callback < index(calls, "setBlock"), "intercept before native FIRE replacement");
        assertTrue(callback < index(calls, "removeBlock"), "intercept before native air replacement");
        assertEquals("net/minecraft/world/level/block/state/BlockState", calls.get(callback).owner);
        assertEquals("(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/entity/LivingEntity;)V",
                calls.get(callback).descriptor);
    }

    @Test
    void effectsActuallyLiveOnBaseFireBlockRatherThanFireBlock() throws IOException {
        List<Call> calls = calls("net/minecraft/world/level/block/BaseFireBlock", "animateTick",
                "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V");
        assertTrue(calls.stream().anyMatch(c -> c.name.equals("playLocalSound")));
        assertTrue(calls.stream().anyMatch(c -> c.name.equals("addParticle")));
    }

    @Test
    void explicitIgnitionOnlyDelegatesToRemnantApi() throws IOException {
        List<Call> calls = calls("com/goodcontent/smolderingblocks/FireEvents", "tryIgnite",
                "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Z");
        assertEquals(List.of(new Call("com/goodcontent/smolderingblocks/CharredRemnants", "tryChar",
                "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Z")), calls);
    }

    private static int index(List<Call> calls, String name) {
        for (int i = 0; i < calls.size(); i++) if (calls.get(i).name.equals(name)) return i;
        fail("Missing native call " + name + " in " + calls);
        return -1;
    }

    private static List<Call> calls(String owner, String method, String descriptor) throws IOException {
        List<Call> calls = new ArrayList<>();
        boolean[] found = {false};
        try (InputStream input = NativeFireHookContractTest.class.getClassLoader().getResourceAsStream(owner + ".class")) {
            assertNotNull(input, "Native/authored bytecode must be on the declared test classpath: " + owner);
            new ClassReader(input).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    if (!name.equals(method) || !desc.equals(descriptor)) return null;
                    found[0] = true;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String targetOwner, String targetName, String targetDescriptor, boolean itf) {
                            calls.add(new Call(targetOwner, targetName, targetDescriptor));
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(found[0], "Exact native/authored method exists: " + owner + "." + method + descriptor);
        return calls;
    }
}
