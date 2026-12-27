import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Handle;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.Type;

/**
 * Writes method references whose types differ in each way that LambdaMetafactory takes: the interface has the first type,
 * the source uses the second and the method has the third. Of the 1739 combinations of these types that Java takes, these
 * have each pair of types at least once. javac writes only some of them.
 */
public final class Gen implements Opcodes {
    static final String TYPES = "ZBCSIJFDzbcsijfdONKTV";
    static final String[] NAMES = {"Boolean", "Byte", "Character", "Short", "Integer", "Long", "Float", "Double", "Object", "Number", "Comparable", "String"};
    static final String PARAMETERS =
            "BBB BBD BBF BBI BBJ BBK BBN BBO BBS BBb CCC CCD CCF CCI CCJ CCK CCO CCc DDD DDK DDN DDO DDd FFD FFF "
            + "FFK FFN FFO FFf IID IIF III IIJ IIK IIN IIO IIi JJD JJF JJJ JJK JJN JJO JJj KKK KTK KbJ KcJ KdN KfO "
            + "KiD Kjj KsF KzO NNN NbI NdO Nff NiF NjD NsJ OKO ONO OOO OTO ObS OcI Odd OfD OiJ OjF OsI Ozz SSD SSF "
            + "SSI SSJ SSK SSN SSO SSS SSs TTT ZZK ZZO ZZZ ZZz bbB bbD bbF bbK bbN bbO bbb ccC ccD ccF ccK ccO ccc "
            + "ddD ddK ffF ffK ffN iiI iiK iiN iiO iii jjJ jjK jjN jjO ssD ssK ssN ssO ssS sss zzK zzZ ";
    static final String RESULTS =
            "BBB BBO BBb BbK BbN BbT Bbc Bbd Bbf Bbi Bbj Bbs Bbz CCC CCc CcK CcN CcO CcT Ccz DBT DCK DDB DDF DDd "
            + "DFC DII DJJ DJN DJS DSO Dbj Dcs DdD DdK DdN DdO Ddb Ddc Ddi Ddj Dds Dff Dic Dji Dsb FBK FCN FFB FFT "
            + "FII FIO FIS FJC FJJ FSs Fbi Fcb FfF Ffb Ffc Ffd Ffs Fif Fjj Fsc IBO ICc IIB IIK IIN IIT IIi ISS ISs "
            + "Ibb Ibf Ibj IcC Icd IiI Isz JBN JCO JIC JII JJB JJK JJT JSS JSb Jbs Jcc Jid Jij JjJ JjO Jjf Jjs Jsi "
            + "KBB KCC KDJ KFF KIi KJc KKI KKZ KKz KSS KTT KZN KbO Kcf KdD Kfj Kib Kjd KsK Kzs NBB NDI NFJ NIC NIs "
            + "NJb NND NNF NNS NNz NST Nbd Ndf NfK NfN NfO Nii Njc Nsj OBB OCC ODS OFI OIc OJJ OKB OKC OKD OKF OKJ "
            + "OKK OKN OKO OKS OKT OKb OKc OKd OKf OKi OKj OKs ONB ONI ONJ ONK ONN ONO ONT ONb ONc ONd ONf ONi ONj "
            + "ONs OOB OOC OOD OOF OOI OOJ OOK OON OOO OOS OOT OOZ OOb OOc OOd OOf OOi OOj OOs OOz OSK OTz OZO Obf "
            + "Ocj OdT Ofi Ois OjN Osd Ozb SBK SBb SSB SSs Sbc Sbd Sbi Sbj Sbz SsN SsO SsS SsT Ssf TTK TTN TTO TTT "
            + "TTb TTc TTd TTf TTi TTj TTs TTz VVB VVC VVD VVF VVI VVJ VVK VVN VVO VVS VVT VVV VVZ VVb VVc VVd VVf "
            + "VVi VVj VVs VVz ZZK ZZT ZZZ ZzN ZzO Zzc Zzz bBK bBN bBO bBT bBb bbB bbc bbd bbf bbi bbj bbs bbz cCC "
            + "cCK cCN cCO cCT cCc ccb ccd ccf cci ccj ccs ccz dDB dDC dDD dDF dDI dDJ dDK dDN dDO dDS dDT dDb dDc "
            + "dDf dDi dDj dDs ddd ddz fFB fFC fFF fFI fFJ fFK fFN fFO fFS fFb fFc fFf fFi fFj fFs ffT ffd ffz iIB "
            + "iIC iII iIS iIb iIc iIi iIs iiK iiN iiO iiT iid iif iij iiz jJB jJC jJI jJJ jJN jJO jJS jJc jJi jJj "
            + "jJs jjK jjT jjb jjd jjf jjz sSB sSK sSN sSO sSS sST sSb ssc ssd ssf ssi ssj sss ssz zZN zZO zZz zzK "
            + "zzT zzZ zzb zzc zzd zzf zzi zzj zzs ";
    static final String TEXT = "Ljava/lang/String;";
    static final String OBJECT = "Ljava/lang/Object;";
    static final String MAIN = "com/example/Main";
    static final String CASES = "com/example/Cases";
    static final Handle FACTORY = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",
            false);

    static boolean primitive(char type) {
        return TYPES.indexOf(type) < 8;
    }

    static String name(char type) {
        return "java/lang/" + NAMES[TYPES.indexOf(type) - 8];
    }

    static String descriptor(char type) {
        return type == 'V' || primitive(type) ? String.valueOf(type) : "L" + name(type) + ";";
    }

    static int opcode(char type, int opcode) {
        return Type.getType(descriptor(type)).getOpcode(opcode);
    }

    /** Pushes the value with the number in variable 0. */
    static void value(MethodVisitor m, char type) {
        m.visitVarInsn(ILOAD, 0);
        m.visitMethodInsn(INVOKESTATIC, MAIN, primitive(type) ? "make" + type : "make", "(I)" + (primitive(type) ? type : OBJECT), false);
        if (!primitive(type)) m.visitTypeInsn(CHECKCAST, name(type));
    }

    static void show(MethodVisitor m, char type) {
        if (primitive(type)) {
            String box = name(TYPES.charAt(TYPES.indexOf(type) + 8));
            m.visitMethodInsn(INVOKESTATIC, box, "valueOf", "(" + type + ")L" + box + ";", false);
        }
        m.visitMethodInsn(INVOKESTATIC, MAIN, "show", "(" + OBJECT + ")" + TEXT, false);
        m.visitInsn(ARETURN);
    }

    static void end(MethodVisitor m) {
        m.visitMaxs(0, 0);
        m.visitEnd();
    }

    static void save(ClassWriter cw, Path out, String name) throws Exception {
        cw.visitEnd();
        Path file = out.resolve(name + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, cw.toByteArray());
    }

    /** The method of the interface, or one with the same types. */
    static String method(boolean result, char type) {
        return result ? "(I)" + descriptor(type) : "(" + descriptor(type) + ")" + TEXT;
    }

    static String interfaceOf(boolean result, char declared) {
        return "com/example/" + (result ? "To" : "From") + TYPES.indexOf(declared);
    }

    /** `impl` has the code, and `call` makes the object and calls it. */
    static void one(ClassWriter cw, boolean result, String types) {
        char declared = types.charAt(0);
        char last = types.charAt(2);
        String kind = result ? "Result" : "Parameter";
        MethodVisitor m = cw.visitMethod(ACC_PRIVATE | ACC_STATIC, "impl" + kind + types, method(result, last), null, null);
        m.visitCode();
        if (!result) {
            m.visitVarInsn(opcode(last, ILOAD), 0);
            show(m, last);
        } else {
            if (last != 'V') value(m, last);
            m.visitInsn(opcode(last, IRETURN));
        }
        end(m);
        m = cw.visitMethod(ACC_PRIVATE | ACC_STATIC, "call" + kind + types, "(I)" + TEXT, null, null);
        m.visitCode();
        String of = interfaceOf(result, declared);
        m.visitInvokeDynamicInsn("run", "()L" + of + ";", FACTORY, Type.getMethodType(method(result, declared)),
                new Handle(H_INVOKESTATIC, CASES, "impl" + kind + types, method(result, last), false), Type.getMethodType(method(result, types.charAt(1))));
        if (result) m.visitVarInsn(ILOAD, 0);
        else value(m, declared);
        m.visitMethodInsn(INVOKEINTERFACE, of, "run", method(result, declared), true);
        if (!result) {
            m.visitInsn(ARETURN);
        } else if (declared == 'V') {
            m.visitLdcInsn("nothing");
            m.visitInsn(ARETURN);
        } else {
            show(m, declared);
        }
        end(m);
    }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args[0]);
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(V17, ACC_SUPER | ACC_FINAL, CASES, null, "java/lang/Object", null);
        MethodVisitor all = cw.visitMethod(ACC_STATIC, "all", "(I)V", null, null);
        all.visitCode();
        for (boolean result : new boolean[] {false, true}) {
            String kind = result ? "Result" : "Parameter";
            for (char declared : TYPES.toCharArray()) {
                ClassWriter of = new ClassWriter(0);
                of.visit(V17, ACC_INTERFACE | ACC_ABSTRACT, interfaceOf(result, declared), null, "java/lang/Object", null);
                if (result || declared != 'V') of.visitMethod(ACC_PUBLIC | ACC_ABSTRACT, "run", method(result, declared), null, null).visitEnd();
                save(of, out, interfaceOf(result, declared));
            }
            for (String types : (result ? RESULTS : PARAMETERS).trim().split(" ")) {
                one(cw, result, types);
                Label start = new Label();
                Label end = new Label();
                Label handler = new Label();
                Label next = new Label();
                all.visitTryCatchBlock(start, end, handler, "java/lang/RuntimeException");
                all.visitLdcInsn(kind + " " + types);
                all.visitVarInsn(ASTORE, 1);
                all.visitLabel(start);
                all.visitVarInsn(ILOAD, 0);
                all.visitMethodInsn(INVOKESTATIC, CASES, "call" + kind + types, "(I)" + TEXT, false);
                all.visitVarInsn(ASTORE, 2);
                all.visitVarInsn(ALOAD, 1);
                all.visitVarInsn(ALOAD, 2);
                all.visitMethodInsn(INVOKESTATIC, MAIN, "print", "(" + TEXT + TEXT + ")V", false);
                all.visitLabel(end);
                all.visitJumpInsn(GOTO, next);
                all.visitLabel(handler);
                all.visitFrame(F_FULL, 2, new Object[] {INTEGER, "java/lang/String"}, 1, new Object[] {"java/lang/RuntimeException"});
                all.visitVarInsn(ASTORE, 2);
                all.visitVarInsn(ALOAD, 1);
                all.visitVarInsn(ALOAD, 2);
                all.visitMethodInsn(INVOKESTATIC, MAIN, "print", "(" + TEXT + "Ljava/lang/RuntimeException;)V", false);
                all.visitLabel(next);
                all.visitFrame(F_FULL, 1, new Object[] {INTEGER}, 0, new Object[0]);
            }
        }
        all.visitInsn(RETURN);
        end(all);
        save(cw, out, CASES);
    }
}
