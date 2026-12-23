---
title: Support matrix
tags:
  - zjar
  - reference
---

# Support matrix

The matrix that [plan.md](../plan.md) section 4 asks for. [[support]] has the exact rules for what compiles. This note lists the rest too, so that nothing in the Java 17 class-file format is missing without a word.

It describes class-file version 61.0 and macOS arm64. It is not a claim of Java compatibility: no conformance suite has been run, so nothing here is "conformance-verified".

## Levels

| Level | Meaning |
| --- | --- |
| unsupported | Refused in reachable code with exit code 3 |
| recognized | Read, and named in a report or a refusal, but not compiled |
| implemented | Compiled, but not compared with the JVM |
| tested | Compiled and compared with the JVM at `--opt none` and `--opt speed` |

## Instructions

The 151 instructions in [[support#Instructions]] are tested: `mise run test` fails if one of them is not run by a program that is compared with the JVM. These are the other 51. All of them are decoded, so code that is not reachable may use them.

| Opcode | Instruction | State | Belongs to |
| --- | --- | --- | --- |
| `0x01` | `aconst_null` | unsupported | references, plan.md section 3.3 |
| `0x19` | `aload` | unsupported | references, plan.md section 3.3 |
| `0x2a` | `aload_0` | unsupported | references, plan.md section 3.3 |
| `0x2b` | `aload_1` | unsupported | references, plan.md section 3.3 |
| `0x2c` | `aload_2` | unsupported | references, plan.md section 3.3 |
| `0x2d` | `aload_3` | unsupported | references, plan.md section 3.3 |
| `0x2e` | `iaload` | unsupported | arrays, plan.md section 3.3 |
| `0x2f` | `laload` | unsupported | arrays, plan.md section 3.3 |
| `0x30` | `faload` | unsupported | arrays, plan.md section 3.3 |
| `0x31` | `daload` | unsupported | arrays, plan.md section 3.3 |
| `0x32` | `aaload` | unsupported | arrays, plan.md section 3.3 |
| `0x33` | `baload` | unsupported | arrays, plan.md section 3.3 |
| `0x34` | `caload` | unsupported | arrays, plan.md section 3.3 |
| `0x35` | `saload` | unsupported | arrays, plan.md section 3.3 |
| `0x3a` | `astore` | unsupported | references, plan.md section 3.3 |
| `0x4b` | `astore_0` | unsupported | references, plan.md section 3.3 |
| `0x4c` | `astore_1` | unsupported | references, plan.md section 3.3 |
| `0x4d` | `astore_2` | unsupported | references, plan.md section 3.3 |
| `0x4e` | `astore_3` | unsupported | references, plan.md section 3.3 |
| `0x4f` | `iastore` | unsupported | arrays, plan.md section 3.3 |
| `0x50` | `lastore` | unsupported | arrays, plan.md section 3.3 |
| `0x51` | `fastore` | unsupported | arrays, plan.md section 3.3 |
| `0x52` | `dastore` | unsupported | arrays, plan.md section 3.3 |
| `0x53` | `aastore` | unsupported | arrays, plan.md section 3.3 |
| `0x54` | `bastore` | unsupported | arrays, plan.md section 3.3 |
| `0x55` | `castore` | unsupported | arrays, plan.md section 3.3 |
| `0x56` | `sastore` | unsupported | arrays, plan.md section 3.3 |
| `0xa5` | `if_acmpeq` | unsupported | references, plan.md section 3.3 |
| `0xa6` | `if_acmpne` | unsupported | references, plan.md section 3.3 |
| `0xa8` | `jsr` | refused as malformed | never: JVMS 4.9.1 does not allow it from version 51.0 |
| `0xa9` | `ret` | refused as malformed | never: JVMS 4.9.1 does not allow it from version 51.0 |
| `0xb0` | `areturn` | unsupported | references, plan.md section 3.3 |
| `0xb3` | `putstatic` | unsupported | objects and fields, plan.md section 3.3 |
| `0xb4` | `getfield` | unsupported | objects and fields, plan.md section 3.3 |
| `0xb5` | `putfield` | unsupported | objects and fields, plan.md section 3.3 |
| `0xb7` | `invokespecial` | unsupported | dispatch, plan.md section 3.2 |
| `0xb9` | `invokeinterface` | unsupported | dispatch, plan.md section 3.2 |
| `0xba` | `invokedynamic` | unsupported | bootstrap methods, plan.md section 3.2 |
| `0xbb` | `new` | unsupported | objects and fields, plan.md section 3.3 |
| `0xbc` | `newarray` | unsupported | arrays, plan.md section 3.3 |
| `0xbd` | `anewarray` | unsupported | arrays, plan.md section 3.3 |
| `0xbe` | `arraylength` | unsupported | arrays, plan.md section 3.3 |
| `0xbf` | `athrow` | unsupported | exceptions, plan.md section 3.3 |
| `0xc0` | `checkcast` | unsupported | objects and fields, plan.md section 3.3 |
| `0xc1` | `instanceof` | unsupported | objects and fields, plan.md section 3.3 |
| `0xc2` | `monitorenter` | unsupported | threads, plan.md section 3.4 |
| `0xc3` | `monitorexit` | unsupported | threads, plan.md section 3.4 |
| `0xc5` | `multianewarray` | unsupported | arrays, plan.md section 3.3 |
| `0xc6` | `ifnull` | unsupported | references, plan.md section 3.3 |
| `0xc7` | `ifnonnull` | unsupported | references, plan.md section 3.3 |
| `0xc9` | `jsr_w` | refused as malformed | never: JVMS 4.9.1 does not allow it from version 51.0 |

## Attributes

All attributes of JVMS 4.7. "Checked" means that the contents are checked as the JVM does when it defines the class, and that the attribute has no other effect. "Ignored" attributes only need a valid length.

| Attribute | State | Note |
| --- | --- | --- |
| `ConstantValue` | checked | A static field with a value needs `getstatic`, which is unsupported except for `System.out` |
| `Code` | used | A method with an exception table is refused when it is reachable |
| `StackMapTable` | used | Drives the verifier in reachable methods. In others it is not read |
| `Exceptions` | checked | No effect at run time (JVMS 4.7.5) |
| `InnerClasses` | checked | Read only by reflection |
| `EnclosingMethod` | checked | Read only by reflection |
| `Synthetic` | checked | No effect at run time |
| `Signature` | checked | The constant index is checked, the signature syntax is not. Read only by reflection |
| `SourceFile` | checked | Would name the file in a stack trace. zjar prints none |
| `SourceDebugExtension` | ignored | No meaning for the JVM (JVMS 4.7.11) |
| `LineNumberTable` | checked | Would give the line in a stack trace. zjar prints none |
| `LocalVariableTable` | checked | For debuggers. The ranges are checked in reachable methods |
| `LocalVariableTypeTable` | checked | For debuggers. That each entry matches one in `LocalVariableTable` is not checked |
| `Deprecated` | checked | No effect at run time |
| `RuntimeVisibleAnnotations` | ignored | Read only by reflection |
| `RuntimeInvisibleAnnotations` | ignored | Not visible at run time |
| `RuntimeVisibleParameterAnnotations` | ignored | Read only by reflection |
| `RuntimeInvisibleParameterAnnotations` | ignored | Not visible at run time |
| `RuntimeVisibleTypeAnnotations` | ignored | Read only by reflection |
| `RuntimeInvisibleTypeAnnotations` | ignored | Not visible at run time |
| `AnnotationDefault` | ignored | Read only by reflection |
| `BootstrapMethods` | checked | The constants that use it are unsupported in reachable code |
| `MethodParameters` | checked | Only the length. The entries are read only by reflection |
| `Module` | ignored | Modules are not resolved, plan.md section 3.1 |
| `ModulePackages` | ignored | As `Module` |
| `ModuleMainClass` | ignored | As `Module` |
| `NestHost` | used | Decides whether a private method of another class can be called |
| `NestMembers` | used | As `NestHost` |
| `Record` | checked | Read only by reflection |
| `PermittedSubclasses` | checked | That a subclass is in the list is not checked |

## Features

| Feature | Level | Note |
| --- | --- | --- |
| Class files of version 61.0 | tested | [[support#Input]] |
| Class files of another version | recognized | `inspect` reports them, `build` exits with 3 |
| `int`, `long`, `float` and `double` arithmetic | tested | [[support#Division]], [[support#Floating point]] |
| Static calls | tested | Overloads, inheritance, nestmates and access checks. Interface methods are unsupported |
| `ArithmeticException` that nothing catches | tested | First line of the message and exit code 1. No stack trace |
| Exception handlers, `athrow` | unsupported | plan.md section 3.3 |
| Class initializers | unsupported | An empty one is accepted |
| Objects, fields, arrays, strings | unsupported | plan.md section 3.3 |
| Reference counting | unsupported | The policy is adopted: [[arc-weak-policy]] |
| Virtual, interface and dynamic calls | unsupported | Only `println` of `System.out` |
| `System.out.println` of a number | tested | `int`, `long`, `float` and `double` |
| Any other JDK method | unsupported | |
| Program arguments | unsupported | `main` may not use its array |
| Threads, monitors, reflection, JNI | unsupported | plan.md sections 3.4 and 3.6 |

## Packaging

| Input | Level | Note |
| --- | --- | --- |
| One JAR, stored or deflated | tested | [[support#Input]] |
| `Main-Class` or `--main-class`, own or inherited `main` | tested | |
| `Class-Path`, multi-release JARs | recognized | Refused with exit code 3 |
| Nested JARs, resources | unsupported | They are read as other entries and have no effect |
| Class directories, class path, module path | unsupported | plan.md section 3.1 |

## Targets

| Host and target | Level |
| --- | --- |
| macOS arm64 | tested |
| Every other system | unsupported: `build` exits with 5 |
