---
title: Support matrix
tags:
  - zjar
  - reference
---

# Support matrix

The matrix that [plan.md](../plan.md) section 4 asks for. [[support]] has the exact rules for what compiles. This note lists the rest too, so that nothing in the Java 17 class-file format is missing without a word.

It describes class-file versions 45 to 61.0 and macOS arm64. It is not a claim of Java compatibility: no conformance suite has been run, so nothing here is "conformance-verified".

## Levels

| Level | Meaning |
| --- | --- |
| unsupported | Refused in reachable code with exit code 3 |
| recognized | Read, and named in a report or a refusal, but not compiled |
| implemented | Compiled, but not compared with the JVM |
| tested | Compiled and compared with the JVM at `--opt none` and `--opt speed` |

## Instructions

The 198 instructions in [[support#Instructions]] are tested: `mise run test` fails if one of them is not run by a program that is compared with the JVM. These are the other 4. All of them are decoded, so code that is not reachable may use them.

| Opcode | Instruction | State | Belongs to |
| --- | --- | --- | --- |
| `0xa8` | `jsr` | copied away below version 51.0 | malformed from version 51.0 on (JVMS 4.9.1), [[support#Class files before Java 7]] |
| `0xa9` | `ret` | copied away below version 51.0 | malformed from version 51.0 on (JVMS 4.9.1), [[support#Class files before Java 7]] |
| `0xc9` | `jsr_w` | copied away below version 51.0 | malformed from version 51.0 on (JVMS 4.9.1), [[support#Class files before Java 7]] |

## Attributes

All attributes of JVMS 4.7. "Checked" means that the contents are checked as the JVM does when it defines the class, and that the attribute has no other effect. "Ignored" attributes only need a valid length.

| Attribute | State | Note |
| --- | --- | --- |
| `ConstantValue` | used | The first value of a static field of a primitive type |
| `Code` | used | With the [[support#Exceptions|exception table]] |
| `StackMapTable` | used | Drives the verifier in reachable methods from version 51.0 on. In others it is not read |
| `Exceptions` | tested | Read only by [[support#Reflection|reflection]] (JVMS 4.7.5) |
| `InnerClasses` | checked | Read for the names of [[support#Class objects|class objects]] |
| `EnclosingMethod` | checked | Read for the names of [[support#Class objects|class objects]] |
| `Synthetic` | checked | No effect at run time |
| `Signature` | checked | The constant index is checked, the signature syntax only when [[support#Reflection|reflection]] reads it |
| `SourceFile` | used | The file in [[support#Stack traces|stack traces]] |
| `SourceDebugExtension` | ignored | No meaning for the JVM (JVMS 4.7.11) |
| `LineNumberTable` | used | The lines in [[support#Stack traces|stack traces]] |
| `LocalVariableTable` | checked | For debuggers. The ranges are checked in reachable methods |
| `LocalVariableTypeTable` | checked | For debuggers. That each entry matches one in `LocalVariableTable` is not checked |
| `Deprecated` | checked | No effect at run time |
| `RuntimeVisibleAnnotations` | tested | Read only by [[support#Reflection|reflection]] (JVMS 4.7.16) |
| `RuntimeInvisibleAnnotations` | ignored | Not visible at run time |
| `RuntimeVisibleParameterAnnotations` | tested | Read only by [[support#Reflection|reflection]] (JVMS 4.7.18) |
| `RuntimeInvisibleParameterAnnotations` | ignored | Not visible at run time |
| `RuntimeVisibleTypeAnnotations` | ignored | Read only by methods for annotated types, which zjar refuses |
| `RuntimeInvisibleTypeAnnotations` | ignored | Not visible at run time |
| `AnnotationDefault` | tested | Read only by [[support#Reflection|reflection]] (JVMS 4.7.22) |
| `BootstrapMethods` | tested | [[support#Bootstrap methods]] |
| `MethodParameters` | checked | Read for [[support#Reflection|reflection]] |
| `Module` | tested | [[support#Modules]]. Ignored without `--module-path`, as in Java |
| `ModulePackages` | tested | As `Module` |
| `ModuleMainClass` | tested | As `Module` |
| `NestHost` | used | Decides whether a private method of another class can be called |
| `NestMembers` | used | As `NestHost` |
| `Record` | tested | [[support#Records]]. `isRecord` looks whether it is there |
| `PermittedSubclasses` | checked | That a subclass is in the list is not checked |

## Features

| Feature | Level | Note |
| --- | --- | --- |
| Class files of versions 45 to 61.0 | tested | [[support#Class-file versions]] |
| Preview features | recognized | Refused with exit code 3 |
| Class files of another version | recognized | `inspect` reports them, `build` exits with 3 |
| `int`, `long`, `float` and `double` arithmetic | tested | [[support#Division]], [[support#Floating point]] |
| Static calls | tested | Overloads, inheritance, nestmates, access checks and static interface methods |
| Uncaught exceptions | tested | The message, the stack trace, the causes and exit code 1. `ArithmeticException`, [[support#Arrays|the ones of arrays]], [[support#Objects|of null objects]] and [[support#Exceptions|of the program itself]] |
| Exception handlers, `athrow`, `finally` | tested | [[support#Exceptions|Its own classes and 30 of `java.base`]] |
| Exception messages and causes in Java code | tested | [[support#Exceptions]]. Constructors, `getMessage`, `getLocalizedMessage`, `getCause`, `toString`, `fillInStackTrace`, and subclasses that override them |
| Suppressed exceptions, `initCause`, `try` with resources | tested | [[support#Exceptions]] |
| Stack traces | tested | [[support#Stack traces]]. `printStackTrace`, `getStackTrace`, `setStackTrace`, `StackTraceElement`, `StackWalker`. Without the methods of `java.base` |
| `StackOverflowError` | tested | [[support#Stack overflow]] |
| `OutOfMemoryError` | tested | [[support#Exceptions]]. A program can throw and catch one, but without memory it ends |
| Class initialization | tested | [[support#Static fields and initialization]] |
| Static and instance fields | tested | Of all types whose classes zjar has |
| Arrays | tested | [[support#Arrays]]. Of primitive types, their wrapper classes, `String` and classes in the JAR. `Object[]` could hold itself, so one whose elements change late needs an answer in an [[support#Ownership file]] |
| Objects and constructors | tested | [[support#Objects]]. Of classes in the JAR and `java/lang/Object`, unless they could form a cycle that no [[support#Ownership file]] answers |
| Casts and `instanceof` | tested | [[support#Casts and instanceof]]. To classes in the JAR, `Object`, `String`, wrapper classes and arrays of them and of primitive types |
| String constants, the arguments of `main` | tested | [[support#Strings]]. Interned, stored, passed, cast, printed |
| Methods of `String` that search, cut, join and replace, `switch` on a string | tested | [[support#Strings]] lists them |
| `CharSequence` and `Comparable` | tested | [[support#Strings]]. Without `chars` and `codePoints` |
| `+` with a string | tested | [[support#Text of values]]. Of primitive types, `String` and other objects |
| `StringBuilder`, `StringBuffer` | tested | [[support#StringBuilder]] |
| `String.intern` | tested | [[support#Strings]] |
| Constructors of `String` from text, `char[]`, code points, `StringBuilder` and `StringBuffer` | tested | [[support#Strings]] |
| `String` from and to `byte[]` with a charset | tested | [[support#Bytes and charsets]] |
| `java/util/regex`; `split`, `matches`, `replaceAll` and `replaceFirst` of `String` | tested | [[support#Patterns]]. `\b{g}` and `CANON_EQ` are refused when the program runs |
| `Charset.forName`, `isSupported`, `aliases`, `availableCharsets`, and charsets by name in `String`, readers and writers | tested | [[support#Bytes and charsets]]. All 173 charsets of Java, and those of the program. No `CharsetProvider` |
| Reference counting | tested | Arrays and objects. A program whose objects could form a cycle is refused unless an [[support#Ownership file]] answers it with weak fields or `acyclic`: [[arc-weak-policy]] |
| `equals`, `hashCode` and `toString` of `Object` | tested | [[support#Methods of Object]]. Also of arrays |
| `enum` with `values()`, `valueOf`, `switch` and `compareTo` | tested | [[support#Enums]] |
| `Main.class`, `getClass`, names of classes, `isInstance`, `cast`, `isAssignableFrom`, `getInterfaces`, `getModifiers` | tested | [[support#Class objects]] lists the methods |
| `Class.forName`, `loadClass`, fields, methods, constructors and components of records, `--reflect` | tested | [[support#Reflection]] |
| `java/lang/invoke`: handles, `VarHandle`, call sites, `LambdaMetafactory`, `StringConcatFactory`, and `java/lang/runtime/ObjectMethods` | tested | [[support#Method handles]]. No `defineClass`, no hidden classes |
| Annotations, generic types, `Proxy`, `java/lang/reflect/Array`, classes in classes, sealed classes | tested | [[support#Reflection]]. No annotated types |
| `assert` | tested | [[support#Class objects]]. Always off |
| Boxing, unboxing, `Integer`, `Double` and the other wrapper classes | tested | [[support#Wrapper classes]] lists their methods |
| `java/util/Arrays`, `System.arraycopy` | tested | [[support#Methods for arrays]] lists their methods |
| `ArrayList`, `List.of`, `Arrays.asList`, `Iterable`, `Iterator`, `Collection`, `List`, `AbstractList` | tested | [[support#Collections]]. A list that could hold itself needs an answer in an [[support#Ownership file]] |
| `HashMap`, `HashSet`, `LinkedHashMap`, `LinkedHashSet`, `Collections`, `Map`, `Set`, `Map.of`, `Set.of`, `AbstractMap`, `AbstractSet` | tested | [[support#Collections]]. In the order of Java |
| `ArrayDeque`, `LinkedList`, `PriorityQueue`, `Queue`, `Deque`, `AbstractQueue`, `AbstractSequentialList` | tested | [[support#Collections]] |
| `TreeMap`, `TreeSet`, `SortedMap`, `NavigableMap`, `SortedSet`, `NavigableSet` | tested | [[support#Collections]]. With the comparator calls of Java |
| `EnumMap`, `EnumSet`, `Vector`, `Stack` | tested | [[support#Collections]] |
| `BitSet`, `Hashtable`, `Dictionary`, `Properties`, `IdentityHashMap`, `ConcurrentHashMap`, `ConcurrentMap` | tested | [[support#Collections]]. `Properties` reads and writes files, also as XML |
| `AtomicInteger`, `AtomicLong`, `AtomicBoolean`, `AtomicReference`, their arrays, adders and accumulators | tested | [[support#Atomic values]]. No field updaters |
| `java/util/stream`, `Spliterator`, `Spliterators`, `PrimitiveIterator`, `chars` and `lines` of texts | tested | [[support#Streams]]. A parallel one works in the thread that calls it |
| `java.lang.ref` with `Cleaner`, `WeakHashMap` | tested | [[support#References]]. Objects go when their count is zero, soft references too |
| `Optional` and its forms for numbers, `StringJoiner`, `StringTokenizer` | tested | [[support#Optional values and joined texts]] |
| Other collections and maps | unsupported | plan.md section 3.5 |
| `Math`, `StrictMath`, `Objects` | tested | [[support#Math and Objects]] lists their methods. `Math.sin` and `Math.cos` can differ from a JVM in the last digit |
| `BigInteger`, `BigDecimal`, `MathContext`, `RoundingMode` | tested | [[support#Big numbers]]. Random primes are other ones than in Java |
| `java.time` with `chrono`, `format`, `temporal` and `zone` | tested | [[support#Dates and times]]. Only the ISO calendar, and texts in English |
| `java/util/Date`, `Calendar`, `GregorianCalendar`, `TimeZone`, `SimpleTimeZone` | tested | [[support#Date and Calendar]]. Only the Gregorian calendar |
| `java.text`: numbers, dates, messages, attributed texts; `java/util/Currency` | tested | [[support#Formats of java.text]]. Numbers in all locales, words in English |
| `java/util/Locale` | tested | [[support#Locales]]. A program that asks for words that are not English stops |
| `java.text.Normalizer` | tested | [[support#Formats of java.text]] |
| `java.text.CompactNumberFormat` | tested | [[support#Formats of java.text]]. All locales |
| `java.text`: `Collator`, `RuleBasedCollator`, `CollationKey`, `CollationElementIterator` | tested | [[support#Formats of java.text]]. All locales |
| `java.text.BreakIterator` | tested | [[support#Formats of java.text]]. Not for Thai words and lines |
| `java.text.Bidi` | tested | [[support#Formats of java.text]] |
| `Random`, `RandomGenerator`, `SplittableRandom`, `SecureRandom` | tested | [[support#Random numbers]]. The numbers of Java for each seed, and streams of them |
| `java.util.zip` | tested | [[support#Checksums, digests and compressed files]]. The compressed bytes of Java |
| `Base64`, `HexFormat`, `UUID`, `MessageDigest` | tested | [[support#Checksums, digests and compressed files]]. No providers |
| `ServiceLoader` | tested | [[support#Services]]. No module layers |
| `ClassLoader` | tested | [[support#Class loaders]]. Finds resources and services, and loads no classes |
| `URI`, `URLEncoder`, `URLDecoder`, `URL`, `InetAddress` | tested | [[support#Addresses]] |
| `URLConnection`, `JarURLConnection` | tested | [[support#Addresses]]. Files, JARs, HTTP and HTTPS, others stop the program |
| `ResourceBundle` | tested | [[support#Resource bundles]]. No modules |
| `java.util.jar` | tested | [[support#JAR files]]. No signatures |
| `Socket`, `ServerSocket`, `InetSocketAddress` | tested | [[support#Sockets]]. Also through SOCKS and HTTP proxies |
| `DatagramSocket`, `MulticastSocket`, `NetworkInterface` | tested | [[support#Datagrams and network interfaces]] |
| `SocketChannel`, `ServerSocketChannel`, `DatagramChannel`, `Pipe`, `Selector` | tested | [[support#Channels of sockets]]. No UNIX sockets, no asynchronous channels |
| `HttpURLConnection`, `Authenticator`, `ProxySelector`, `CookieManager`, `HttpCookie` | tested | [[support#HTTP]] |
| `HttpsURLConnection`, `SSLSocketFactory`, `SSLSocket`, `SSLContext` | tested | [[support#HTTPS and TLS]]. Clients with TLS 1.2, also with certificates of their own. Trust and key managers of the program |
| `KeyStore`, `TrustManagerFactory`, `KeyManagerFactory`, private keys of RSA and EC | tested | [[support#Key stores and trust]]. Reads JKS and PKCS12. No `store` |
| `Signature`, `KeyPairGenerator`, `KeyFactory` | tested | [[support#Signatures and pairs of keys]]. RSA, and EC on P-256, P-384 and P-521. No DSA, no EdDSA, no other providers |
| `Cipher`, `Mac`, `SecretKeyFactory`, `KeyGenerator`, `KeyAgreement`, `SealedObject` | tested | [[support#Ciphers and keys]]. AES with ECB, CBC, CTR and GCM, RSA with PKCS #1 and OAEP, HMAC, PBKDF2, ECDH. No other providers |
| `X509Certificate`, `CertificateFactory`, `X500Principal`, public keys of RSA and EC | tested | [[support#Certificates]]. No `CertPath`, no `CRL` |
| `java.net.http` | tested | [[support#java.net.http]]. HTTP/1.1. No `WebSocket` |
| The rest of `java.net`, `java.security` and `javax.crypto` | unsupported | plan.md section 3.5 |
| `Scanner` | tested | [[support#Scanner]]. No groups after a number |
| `File`, `FileDescriptor`, streams, readers and writers of files | tested | [[support#Files]] |
| `RandomAccessFile`, data, push-back, sequence, line number, filter and piped streams, `StreamTokenizer` | tested | [[support#Other streams]] |
| `ObjectOutputStream` and `ObjectInputStream`, with `Externalizable` and `ObjectStreamClass` | tested | [[support#Streams of objects]]. Stops at lambdas, proxies, circles and some classes of the library; no `ObjectInputFilter` |
| `Path`, `Files`, `FileSystem`, `FileTime` and the rest of `java.nio.file` | tested | [[support#Paths]]. No watching, owners, attribute views or other file systems |
| `ByteBuffer`, `CharBuffer` and the other buffers, `ByteOrder`, `CharsetDecoder` and `CharsetEncoder` with buffers | tested | [[support#Buffers]]. No mapped files |
| `FileChannel`, `Channels`, `Files.newByteChannel`, `getChannel` | tested | [[support#Channels]]. No `map` |
| `java.util.logging` | tested | [[support#Logs]]. No classes of the program by name, no beans |
| `ProcessBuilder`, `Process`, `ProcessHandle`, `Runtime.exec` | tested | [[support#Processes]] |
| Letters, upper and lower case, names, blocks, scripts and other classes of characters in `Character` and `String` | tested | [[support#Characters]]. As in no language: a JVM of a Turkish, Azerbaijani or Lithuanian user has other cases |
| Code points of a string (`codePointAt`, `appendCodePoint`, `toChars`) | tested | [[support#Code points]] |
| `clone` of an array | tested | [[support#Arrays]] |
| `clone` of other objects | tested | [[support#Objects]] |
| `finalize` | unsupported | plan.md section 3.6 |
| Virtual, interface, private and superclass calls | tested | [[support#Method calls]]. Of methods in the JAR, with default methods |
| Records | tested | [[support#Records]] |
| Lambdas and method references | tested | [[support#Lambdas]]. `Serializable` ones too, but not in a stream of objects |
| Other dynamic calls, dynamic constants, constants of handles and types of methods | tested | [[support#Bootstrap methods]] |
| `System.exit`, `console`, `nanoTime`, `currentTimeMillis`, `identityHashCode`, `lineSeparator`, `gc`, `getenv`, properties; `Runtime` | tested | [[support#System]] lists the properties and methods. No security manager |
| `print` and `println` of `System.out` and `System.err` | tested | [[support#Printing]]. Of primitive types, objects and `char[]` |
| `System.in`, `InputStream`, `OutputStream` and those with a filter, a buffer or an array | tested | [[support#Streams of bytes]] |
| `Reader`, `InputStreamReader`, `BufferedReader`, `StringReader`, `Appendable` | tested | [[support#Readers]] |
| `Writer`, `OutputStreamWriter`, `BufferedWriter`, `StringWriter`, `PrintWriter`, `PrintStream`, `System.setOut`, `System.setErr` | tested | [[support#Writers and print streams]] |
| `String.format`, `formatted`, `printf`, `Formatter`, `Formattable` | tested | [[support#Formats]]. Numbers in all locales, the words of dates in English |
| Any other JDK method | unsupported | |
| Program arguments | tested | [[support#Strings]]. Read as UTF-8 whatever the locale |
| `synchronized` | tested | [[support#Monitors]] |
| `Thread`, `ThreadLocal`, `wait` and `notify`, `Timer`, shutdown hooks | tested | [[support#Threads]]. Hooks also run when a signal ([[support#System]]) ends the program. One thread runs at a time, so they do not make a program faster |
| `java/util/concurrent` with its locks, queues, pools and futures | tested | [[support#Threads]] lists what is there and what is not |
| Virtual threads | unsupported | They are not part of Java 17 |
| JNI | unsupported | plan.md section 3.6 |

## Packaging

| Input | Level | Note |
| --- | --- | --- |
| One JAR, stored or deflated | tested | [[support#Input]] |
| `Main-Class` or `--main-class`, own or inherited `main` | tested | |
| `Class-Path`, `--class-path`: JARs and class directories | tested | [[support#Class path]] |
| Resources: `getResource`, `getResources` and `getResourceAsStream` of `Class` and `ClassLoader` | tested | [[support#Resources]]. Names of class files and directories stop the program, and so does the text of an address |
| Multi-release JARs | tested | [[support#Multi-release JARs]] |
| Signed JARs | recognized | Refused with exit code 3 |
| JARs in a JAR, as Spring Boot packs them | tested | [[support#JARs in a JAR]]. Other launchers are refused |
| `--module-path`: modules, automatic modules, with a class path | tested | [[support#Modules]]. No reflection on another module, none of the `--add-*` options |

## Targets

| Host and target | Level |
| --- | --- |
| macOS arm64 | tested |
| Every other system | unsupported: `build` exits with 5 |
