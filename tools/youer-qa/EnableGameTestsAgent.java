import java.lang.instrument.*;
import java.security.ProtectionDomain;
import jdk.internal.org.objectweb.asm.*;

/** QA only: enable GameTest registration in production without altering movement or collision. */
public final class EnableGameTestsAgent {
  public static void premain(String args, Instrumentation instrumentation) {
    instrumentation.addTransformer(
        new ClassFileTransformer() {
          public byte[] transform(
              ClassLoader l, String n, Class<?> t, ProtectionDomain d, byte[] in) {
            if (n.equals("net/minecraft/gametest/framework/TestCommand")) {
              var w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
              new ClassReader(in)
                  .accept(
                      new ClassVisitor(Opcodes.ASM8, w) {
                        public MethodVisitor visitMethod(
                            int a, String n, String d, String sig, String[] e) {
                          var m = super.visitMethod(a, n, d, sig, e);
                          if (!n.equals("say") || !d.contains("Ljava/lang/String;")) return m;
                          return new MethodVisitor(Opcodes.ASM8, m) {
                            public void visitCode() {
                              super.visitCode();
                              visitFieldInsn(
                                  Opcodes.GETSTATIC,
                                  "java/lang/System",
                                  "out",
                                  "Ljava/io/PrintStream;");
                              visitVarInsn(Opcodes.ALOAD, 1);
                              visitMethodInsn(
                                  Opcodes.INVOKEVIRTUAL,
                                  "java/io/PrintStream",
                                  "println",
                                  "(Ljava/lang/String;)V",
                                  false);
                            }
                          };
                        }
                      },
                      0);
              return w.toByteArray();
            }
            if (!n.equals("net/neoforged/neoforge/gametest/GameTestHooks")) return null;
            var w = new ClassWriter(0);
            new ClassReader(in)
                .accept(
                    new ClassVisitor(Opcodes.ASM8, w) {
                      public MethodVisitor visitMethod(
                          int a, String n, String d, String s, String[] e) {
                        var m = super.visitMethod(a, n, d, s, e);
                        if (n.equals("isGametestEnabled") && d.equals("()Z")) {
                          m.visitCode();
                          m.visitInsn(Opcodes.ICONST_1);
                          m.visitInsn(Opcodes.IRETURN);
                          m.visitMaxs(1, 0);
                          m.visitEnd();
                          return null;
                        }
                        return m;
                      }
                    },
                    0);
            System.out.println("[Roads QA] Enabled production GameTest registration only.");
            return w.toByteArray();
          }
        });
  }
}
