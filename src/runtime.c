// C code that link.zig compiles into every executable: `main`, the text
// of values, uncaught exceptions, and the arrays.

#include <dirent.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <grp.h>
#include <ifaddrs.h>
#include <limits.h>
#include <malloc/malloc.h>
#include <math.h>
#include <net/if.h>
#include <net/if_dl.h>
#include <netdb.h>
#include <netinet/in.h>
#include <netinet/tcp.h>
#include <poll.h>
#include <pthread.h>
#include <pwd.h>
#include <signal.h>
#include <spawn.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/event.h>
#include <sys/ioctl.h>
#include <sys/mman.h>
#include <sys/mount.h>
#include <sys/resource.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/sysctl.h>
#include <sys/wait.h>
#include <termios.h>
#include <time.h>
#include <unistd.h>

// Java throws this one like any other, but here nothing can catch it.
__attribute__((noreturn)) static void end_without(const char *what) {
    fflush(stdout);
    fprintf(stderr, "Exception in thread \"main\" java.lang.OutOfMemoryError: %s\n", what);
    exit(1);
}

__attribute__((noreturn)) static void out_of_memory(void) {
    end_without("Java heap space");
}

// Text that grows, in UTF-16.
struct text {
    uint16_t *units;
    size_t length, room;
};

static void put(struct text *text, const uint16_t *units, size_t length) {
    if (text->room - text->length < length) {
        text->room = 2 * text->room + length;
        text->units = realloc(text->units, text->room * sizeof *units);
        if (text->units == NULL) out_of_memory();
    }
    if (length != 0) memcpy(text->units + text->length, units, length * sizeof *units);
    text->length += length;
}

// Of a class file, so in modified UTF-8 (JVMS 4.4.7), or ASCII.
static void put_text(struct text *text, const char *string) {
    const unsigned char *in = (const unsigned char *)string;
    while (*in != 0) {
        uint16_t unit = *in++;
        if (unit >= 0xE0) {
            unit = (uint16_t)(unit << 12 | (in[0] & 0x3F) << 6 | (in[1] & 0x3F));
            in += 2;
        } else if (unit >= 0x80) {
            unit = (uint16_t)((unit & 0x1F) << 6 | (*in++ & 0x3F));
        }
        put(text, &unit, 1);
    }
}

static void put_long(struct text *text, int64_t v) {
    uint16_t units[20];
    size_t at = 20;
    uint64_t rest = v < 0 ? -(uint64_t)v : (uint64_t)v;
    do units[--at] = (uint16_t)('0' + rest % 10);
    while ((rest /= 10) != 0);
    if (v < 0) units[--at] = '-';
    put(text, units + at, 20 - at);
}

// Text of a double and a float is what Double.toString and Float.toString of
// Java 17 return. That is not always the shortest decimal
// that reads back as the same value (Java 19 changed it), so neither printf
// nor a shortest-digits algorithm gives the same text.

// An unsigned integer, least significant word first. The largest one needed
// is below 2^1090: 2^1074, for the smallest double, times small factors.
enum { words = 36 };
typedef struct {
    uint32_t word[words];
} big;

static big shifted(uint64_t v, int by) {
    big a = {{0}};
    int at = by / 32;
    a.word[at] = (uint32_t)(v << by % 32);
    a.word[at + 1] = (uint32_t)(v << by % 32 >> 32);
    if (by % 32 != 0) a.word[at + 2] = (uint32_t)(v >> (64 - by % 32));
    return a;
}

static big times(big a, uint32_t factor) {
    uint64_t carry = 0;
    for (int i = 0; i < words; i++) {
        carry += (uint64_t)a.word[i] * factor;
        a.word[i] = (uint32_t)carry;
        carry >>= 32;
    }
    return a;
}

static big sum(big a, const big *b) {
    uint64_t carry = 0;
    for (int i = 0; i < words; i++) {
        carry += (uint64_t)a.word[i] + b->word[i];
        a.word[i] = (uint32_t)carry;
        carry >>= 32;
    }
    return a;
}

// b must not be larger than a.
static big difference(big a, const big *b) {
    uint64_t borrow = 0;
    for (int i = 0; i < words; i++) {
        uint64_t v = (uint64_t)a.word[i] - b->word[i] - borrow;
        a.word[i] = (uint32_t)v;
        borrow = v >> 63;
    }
    return a;
}

static uint64_t low64(const big *a) {
    return (uint64_t)a->word[1] << 32 | a->word[0];
}

// Negative, zero or positive as a is less than, equal to or more than b.
static int compare(const big *a, const big *b) {
    for (int i = words - 1; i >= 0; i--) {
        if (a->word[i] != b->word[i]) return a->word[i] < b->word[i] ? -1 : 1;
    }
    return 0;
}

// Decimal digits d1 d2 d3 ... without trailing zeros; the value they stand
// for is d1.d2d3... * 10^exponent.
struct decimal {
    char digits[24];
    int count;
    int exponent;
};

static void trim(struct decimal *d) {
    while (d->count > 1 && d->digits[d->count - 1] == '0') d->count--;
}

// A whole number below 2^63 is printed from its integer value. When it has
// `spare` more bits than the type's precision, as many low decimal digits as
// 2^spare can fill are rounded away, a half upwards.
static void whole(struct decimal *d, uint64_t v, int spare) {
    int dropped = 0;
    if (spare > 1) {
        uint64_t unit = 1;
        for (uint64_t limit = UINT64_C(1) << spare; limit / unit >= 10; unit *= 10) dropped++;
        v = v / unit + (dropped > 0 && v % unit >= unit / 2);
    }
    d->count = snprintf(d->digits, sizeof d->digits, "%llu", (unsigned long long)v);
    d->exponent = d->count - 1 + dropped;
    trim(d);
}

static int min(int a, int b) {
    return a < b ? a : b;
}

// The number of bits of 5^n, or 64 when it does not fit in 63 bits.
static int bits_of_5_to(int n) {
    if (n >= 27) return 64;
    uint64_t v = 1;
    while (n-- > 0) v *= 5;
    return 64 - __builtin_clzll(v);
}

static int64_t wrap(uint64_t v, int width) {
    return width == 32 ? (int32_t)v : (int64_t)v;
}

// Generates digits of odd * 2^twos until what is left, `rest`, is less than
// the distance `half` = 2^half_twos within which a decimal reads back as the
// same value, or until adding `half` reaches the next larger digit.
//
// Java 17 does this in int or long arithmetic when it expects the operands
// to fit, and the sum of rest and half can overflow there. That changes the
// last digit of some values between 1.9E25 and 3.9E25, for example, so the
// two decisions are made at the same width and on the same scale here.
//
// `always_two` tells of a text from `format`, where all values have at least
// two digits before they are rounded.
static void fractional(struct decimal *d, uint64_t odd, int twos, int half_twos, bool always_two) {
    // The tangent of log10 at 1.5 never lies below it: the exponent is right
    // or one too high, and then the first digit is 0.
    int log2 = 63 - __builtin_clzll(odd);
    double significand = (double)odd / (double)(UINT64_C(1) << log2);
    double estimate = (significand - 1.5) * 0.289529654 + 0.176091259 + (twos + log2) * 0.301029995663981;
    d->exponent = (int)estimate;
    if (d->exponent > estimate) d->exponent--;

    // The value is rest / unit * 10^d->exponent, without a common factor 2.
    int rest_tens = d->exponent < 0 ? -d->exponent : 0;
    int unit_tens = d->exponent > 0 ? d->exponent : 0;
    int rest_twos = twos + rest_tens;
    half_twos += rest_tens;
    int common = min(unit_tens, min(rest_twos, half_twos));
    int rest_bits = log2 + 1 + rest_twos - common + bits_of_5_to(rest_tens);
    int unit_bits = unit_tens - common + 1 + bits_of_5_to(unit_tens + 1);
    int width = rest_bits < 32 && unit_bits < 32 ? 32 : rest_bits < 64 && unit_bits < 64 ? 64 : 0;
    big rest = shifted(odd, rest_twos - common);
    big half = shifted(1, half_twos - common);
    big unit = shifted(1, unit_tens - common);
    for (int i = 0; i < rest_tens; i++) {
        rest = times(rest, 5);
        half = times(half, 5);
    }
    for (int i = 0; i < unit_tens; i++) unit = times(unit, 5);

    bool low, high;
    d->count = 0;
    do {
        int digit = 0;
        while (compare(&rest, &unit) >= 0) {
            rest = difference(rest, &unit);
            digit++;
        }
        // From here on for the next digit, so everything is ten times larger.
        rest = times(rest, 10);
        half = times(half, 10);
        if (width == 0) {
            big reach = sum(rest, &half), next = times(unit, 10);
            low = compare(&rest, &half) < 0;
            high = compare(&reach, &next) >= 0;
        } else {
            int64_t distance = wrap(low64(&half), width);
            low = distance <= 0 || (int64_t)low64(&rest) < distance;
            high = distance <= 0 || wrap(low64(&rest) + (uint64_t)distance, width) > (int64_t)(low64(&unit) * 10);
        }
        if (d->count == 0 && digit == 0 && !high) {
            d->exponent--;
            low = false;
            continue;
        }
        d->digits[d->count++] = (char)('0' + digit);
        // At least two digits here, so 4.9E-324 and not 5E-324.
        if (d->count == 1 && (always_two || d->exponent < -3 || d->exponent >= 8)) low = high = false;
    } while (!low && !high);

    // Both the digits so far and the next larger ones may read back as the
    // value: take the nearer, or the even one.
    big twice = sum(rest, &rest), next = times(unit, 10);
    int nearer = compare(&twice, &next);
    bool odd_digit = (d->digits[d->count - 1] - '0') % 2 != 0;
    if (high && (!low || nearer > 0 || (nearer == 0 && odd_digit))) {
        int i = d->count - 1;
        while (i > 0 && d->digits[i] == '9') d->digits[i--] = '0';
        if (d->digits[i] == '9') {
            d->digits[i] = '1';
            d->exponent++;
        } else {
            d->digits[i]++;
        }
    }
    trim(d);
}

// Of fraction * 2^exponent, which is not 0. `precision` is the number of bits in
// the significand of the type.
static struct decimal decimal_of(uint64_t fraction, int exponent, int precision, bool always_two) {
    int zeros = __builtin_ctzll(fraction);
    int bits = 64 - __builtin_clzll(fraction) + exponent;
    struct decimal d;
    if (exponent + zeros >= 0 && bits <= 63) {
        whole(&d, fraction >> zeros << (exponent + zeros), bits - precision - 2);
    } else {
        // Half the distance to a neighbour. Below a power of two that one is
        // half as far away, and Java 17 uses its distance on both sides.
        bool power_of_two = fraction >> zeros == 1;
        fractional(&d, fraction >> zeros, exponent + zeros, exponent - 1 - power_of_two, always_two);
    }
    return d;
}

// Of a value with this magnitude.
static void put_finite(struct text *text, bool negative, uint64_t fraction, int exponent, int precision) {
    const char *sign = negative ? "-" : "";
    if (fraction == 0) {
        put_text(text, negative ? "-0.0" : "0.0");
        return;
    }
    struct decimal d = decimal_of(fraction, exponent, precision, false);
    char out[sizeof d.digits + 16];
    if (d.exponent >= 7 || d.exponent < -3) {
        snprintf(out, sizeof out, "%s%c.%.*sE%d", sign, d.digits[0], d.count > 1 ? d.count - 1 : 1,
                 d.count > 1 ? d.digits + 1 : "0", d.exponent);
    } else if (d.exponent < 0) {
        snprintf(out, sizeof out, "%s0.%.*s%.*s", sign, -d.exponent - 1, "00", d.count, d.digits);
    } else {
        int before = d.exponent + 1;
        while (d.count <= before) d.digits[d.count++] = '0';
        snprintf(out, sizeof out, "%s%.*s.%.*s", sign, before, d.digits, d.count - before, d.digits + before);
    }
    put_text(text, out);
}

// What the program puts together. It runs no code before it is done with that.
static struct text written;

void zjar_text_int(int32_t v) {
    put_long(&written, v);
}

void zjar_text_long(int64_t v) {
    put_long(&written, v);
}

void zjar_text_char(int32_t v) {
    uint16_t unit = (uint16_t)v;
    put(&written, &unit, 1);
}

void zjar_text_boolean(int32_t v) {
    put_text(&written, v != 0 ? "true" : "false");
}

void zjar_text_double(double v) {
    uint64_t bits;
    memcpy(&bits, &v, sizeof bits);
    int biased = (int)(bits >> 52) & 0x7ff;
    uint64_t fraction = bits & ((UINT64_C(1) << 52) - 1);
    bool negative = bits >> 63 != 0;
    if (biased == 0x7ff) {
        put_text(&written, fraction != 0 ? "NaN" : negative ? "-Infinity" : "Infinity");
    } else if (biased == 0) {
        put_finite(&written, negative, fraction, -1074, 53);
    } else {
        put_finite(&written, negative, fraction | UINT64_C(1) << 52, biased - 1075, 53);
    }
}

void zjar_text_float(float v) {
    uint32_t bits;
    memcpy(&bits, &v, sizeof bits);
    int biased = (int)(bits >> 23) & 0xff;
    uint32_t fraction = bits & ((UINT32_C(1) << 23) - 1);
    bool negative = bits >> 31 != 0;
    if (biased == 0xff) {
        put_text(&written, fraction != 0 ? "NaN" : negative ? "-Infinity" : "Infinity");
    } else if (biased == 0) {
        put_finite(&written, negative, fraction, -149, 24);
    } else {
        put_finite(&written, negative, fraction | UINT32_C(1) << 23, biased - 150, 24);
    }
}

// The type of an array or another object. llvm_emit.zig writes these, and
// knows the layout of the objects too.
struct type {
    // As in a class file.
    const char *name;
    // Of an element of an array, or of the whole object.
    size_t size;
    // Of the arrays in an array, if one instruction makes both.
    const struct type *component;
    // Of the superclass. Null for an array and for java.lang.Object.
    const struct type *super;
    // Where the fields of the class and of those above it hold references, in
    // bytes from the start of the object.
    int64_t reference_count;
    const int32_t *references;
    // For casts, among those of all types. The compiled code reads it, and
    // the methods of a class, which follow.
    int64_t number;
    // Of an array with references: a bit for each type, by number, whose
    // objects it can hold.
    const uint8_t *holds;
    // Their weak fields follow in `references`.
    int64_t weak_count;
    // The object of java.lang.Class, if the program can get it.
    struct object *class;
    // Whether it is of a `java.lang.ref.Reference`.
    int64_t refers;
};
_Static_assert(sizeof(struct type) == 88, "llvm_emit.zig");
_Static_assert(offsetof(struct type, class) == 72, "llvm_emit.zig");
_Static_assert(offsetof(struct type, number) == 48, "llvm_emit.zig");
_Static_assert(offsetof(struct type, holds) == 56, "llvm_emit.zig");

struct object {
    const struct type *type;
    union {
        // How many locals, stack slots, fields and elements of arrays hold a
        // reference to the object. It is freed when none is left.
        int64_t count;
        // While it is freed: the next one to free.
        struct object *next;
    };
};

struct array {
    struct object object;
    int32_t length;
    // Of a string that `intern` made the one with its text.
    bool interned;
    _Alignas(8) char elements[];
};
_Static_assert(sizeof(struct object) == 16, "program.zig");
_Static_assert(offsetof(struct object, count) == 8, "llvm_emit.zig");
_Static_assert(offsetof(struct array, length) == 16, "llvm_emit.zig");
_Static_assert(offsetof(struct array, elements) == 24, "llvm_emit.zig");

// Calls `with` for everything that the object holds, also for null, but not for
// what is in a weak field. A list can be long, so `with` must not call this.
static void each_reference(struct object *object, void (*with)(struct object *)) {
    if (object->type->holds != NULL) {
        struct array *array = (struct array *)object;
        for (int32_t i = 0; i < array->length; i++) with(((struct object **)array->elements)[i]);
    }
    const struct type *type = object->type;
    for (int64_t i = 0; i < type->reference_count; i++) {
        with(*(struct object **)((char *)object + type->references[i]));
    }
}

#if defined(ZJAR_REPORT_LEAKS) || defined(ZJAR_WEAK_FIELDS)
// What is in front of an object.
struct front {
#ifdef ZJAR_REPORT_LEAKS
    // Every object that is not freed, in a ring.
    struct front *next, *previous;
#endif
#ifdef ZJAR_WEAK_FIELDS
    // How many weak fields hold the object, and one more until it is freed.
    // The memory stays until none is left, so that a weak field can tell.
    int64_t weak;
#endif
};

static struct front *front(struct object *object) {
    return (struct front *)object - 1;
}
#endif

#ifdef ZJAR_REPORT_LEAKS
static struct front live = {.next = &live, .previous = &live};

static void leave_ring(struct front *at) {
    at->previous->next = at->next;
    at->next->previous = at->previous;
}
#endif

#if !defined(ZJAR_REPORT_LEAKS) && !defined(ZJAR_WEAK_FIELDS)
#define ZJAR_POOL
// Small objects come from here, which takes a third of the time of `calloc`
// and `free`. The space is cut into blocks, and each has objects of one size.
// It is only an address range: the system gives memory for what is used. What
// is freed is kept for others of its size. One thread at a time runs code that
// makes or frees an object (docs/support.md, Threads).
enum { grain = 16, largest = 256, block_size = 1 << 16, block_count = 1 << 20 };
struct hole {
    struct hole *next;
};
static char *pool_space;
static uint8_t grains_of[block_count];
static size_t blocks;
// For each size in grains: those that were freed, and the rest of a block.
static struct hole *holes[largest / grain + 1];
static struct { char *at, *end; } rest_of[largest / grain + 1];

// Null when there is no space left.
static __attribute__((noinline)) void *allocate_in_new_block(size_t grains) {
    if (pool_space == NULL) {
        void *mapped = mmap(NULL, (size_t)block_size * block_count, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANON | MAP_NORESERVE, -1, 0);
        if (mapped == MAP_FAILED) blocks = block_count;
        else pool_space = mapped;
    }
    if (blocks == block_count) return NULL;
    char *block = pool_space + blocks * block_size;
    grains_of[blocks++] = (uint8_t)grains;
    size_t size = grains * grain;
    rest_of[grains].at = block + size;
    rest_of[grains].end = block + block_size / size * size;
    return block;
}

static void *allocate_small(size_t grains) {
    struct hole *hole = holes[grains];
    if (hole != NULL) {
        holes[grains] = hole->next;
        uint64_t *words = (uint64_t *)hole;
        // The empty assembly keeps the compiler from calling `bzero` instead,
        // which takes longer for so little.
        for (size_t i = 0; i < grains; i++) {
            words[2 * i] = words[2 * i + 1] = 0;
            __asm__("" : "+r"(i));
        }
        return hole;
    }
    char *at = rest_of[grains].at;
    if (at == rest_of[grains].end) return allocate_in_new_block(grains);
    rest_of[grains].at = at + grains * grain;
    return at;
}
#endif

static void *allocate(size_t size) {
#ifdef ZJAR_POOL
    if (size <= largest) {
        void *made = allocate_small((size + grain - 1) / grain);
        if (made != NULL) return made;
    }
#endif
#if defined(ZJAR_REPORT_LEAKS) || defined(ZJAR_WEAK_FIELDS)
    struct front *made = calloc(1, sizeof *made + size);
    if (made == NULL) return NULL;
#ifdef ZJAR_REPORT_LEAKS
    made->next = live.next;
    made->previous = &live;
    live.next->previous = made;
    live.next = made;
#endif
#ifdef ZJAR_WEAK_FIELDS
    made->weak = 1;
#endif
    return made + 1;
#else
    return calloc(1, size);
#endif
}

static void deallocate(struct object *object) {
#ifdef ZJAR_REPORT_LEAKS
    leave_ring(front(object));
#endif
#if defined(ZJAR_REPORT_LEAKS) || defined(ZJAR_WEAK_FIELDS)
    free(front(object));
#else
    size_t block = ((size_t)object - (size_t)pool_space) / block_size;
    if (pool_space == NULL || block >= block_count) return free(object);
    struct hole *hole = (struct hole *)object;
    hole->next = holes[grains_of[block]];
    holes[grains_of[block]] = hole;
#endif
}

// A string constant starts with this count, and no program can take that many
// away. It has nothing in front, as `allocate` did not make it.
#define constant_count (INT64_C(1) << 62)
static bool is_constant(const struct object *object) {
    return object->count > constant_count / 2;
}

// Why a class cannot be used, for each that failed, and the stack trace of the
// exception that its initialization ended with.
struct failure {
    struct text text;
    struct array *trace, *elements;
    struct failure *next;
};
static struct failure *failures;

#ifdef ZJAR_REPORT_LEAKS
extern struct object **const zjar_roots[];
extern const int64_t zjar_root_count;

// Those that a static field leads to and whose own references are not followed
// yet. They have left the ring, and `next` is the next one here.
static struct front *reached;

static void reach(struct object *object) {
    if (object == NULL || is_constant(object) || front(object)->previous == NULL) return;
    struct front *at = front(object);
    leave_ring(at);
    at->previous = NULL;
    at->next = reached;
    reached = at;
}

// Called when `main` has returned, so only static fields can still lead to an
// object. Each one that they do not reach is a count that went wrong or a
// cycle. This frees nothing.
static void report_leaks(void) {
    for (int64_t i = 0; i < zjar_root_count; i++) reach(*zjar_roots[i]);
    for (const struct failure *failure = failures; failure != NULL; failure = failure->next) {
        reach((struct object *)failure->trace);
        reach((struct object *)failure->elements);
    }
    while (reached != NULL) {
        struct object *object = (struct object *)(reached + 1);
        reached = reached->next;
        each_reference(object, reach);
    }
    for (struct front *at = live.next; at != &live; at = at->next) {
        const struct object *object = (const struct object *)(at + 1);
        // Freed, but a weak field still holds it.
        if (object->count == 0) continue;
        fprintf(stderr, "zjar: leaked %s, count %lld\n", object->type->name, (long long)object->count);
    }
}
#endif

#ifdef ZJAR_WEAK_FIELDS
static void release_weak(struct object *object) {
    if (object != NULL && !is_constant(object) && --front(object)->weak == 0) deallocate(object);
}

void zjar_store_weak(struct object **field, struct object *object) {
    struct object *old = *field;
    if (object != NULL && !is_constant(object)) front(object)->weak++;
    *field = object;
    release_weak(old);
}

// Reads a weak field, and counts the result. Java would still have an object
// that was freed here, so there is no right answer for one, not even null.
struct object *zjar_load_weak(struct object *const *field, const char *name) {
    struct object *object = *field;
    if (object == NULL) return NULL;
    if (object->count == 0) {
        fflush(stdout);
        fprintf(stderr, "zjar: %s is weak in the ownership file, but is read after its object was freed\n", name);
        exit(70);
    }
    object->count++;
    return object;
}

static void each_weak(struct object *object, void (*with)(struct object *)) {
    const struct type *type = object->type;
    for (int64_t i = 0; i < type->weak_count; i++) {
        with(*(struct object **)((char *)object + type->references[type->reference_count + i]));
    }
}
#endif

// Returns how many bytes it puts.
static int put_utf_8(unsigned char *bytes, uint32_t character) {
    int more = character < 0x80 ? 0 : character < 0x800 ? 1 : character < 0x10000 ? 2 : 3;
    bytes[0] = (unsigned char)(more == 0 ? character : (0xFF00 >> (more + 1) & 0xFF) | character >> 6 * more);
    for (int i = 1; i <= more; i++) bytes[i] = 0x80 | (character >> 6 * (more - i) & 0x3F);
    return more + 1;
}

// Writes UTF-8. A surrogate that is not in a pair becomes a question mark.
static void write_units(FILE *file, const uint16_t *units, size_t length) {
    for (size_t i = 0; i < length; i++) {
        uint32_t c = units[i];
        if (c >= 0xD800 && c < 0xE000) {
            bool pair = c < 0xDC00 && i + 1 < length && (units[i + 1] & 0xFC00) == 0xDC00;
            c = pair ? 0x10000 + ((c & 0x3FF) << 10 | (units[++i] & 0x3FF)) : '?';
        }
        unsigned char bytes[4];
        int size = put_utf_8(bytes, c);
        for (int at = 0; at < size; at++) putc_unlocked(bytes[at], file);
    }
}

static const uint16_t *units_of(const struct array *string) {
    return (const uint16_t *)string->elements;
}

static void put_string(struct text *text, const struct array *string) {
    put(text, units_of(string), (size_t)string->length);
}

void zjar_text_string(const struct array *string) {
    if (string == NULL) put_text(&written, "null");
    else put_string(&written, string);
}

// What the program wrote byte by byte. Java keeps so many until the end of a
// line, more output or `flush`, and drops what is left when the program ends.
static struct { unsigned char bytes[128]; size_t count; } kept_bytes[2];
static bool closed[2];
// More was written after that.
static bool lost[2];

void zjar_flush(int32_t is_error) {
    FILE *file = is_error != 0 ? stderr : stdout;
    fwrite(kept_bytes[is_error].bytes, 1, kept_bytes[is_error].count, file);
    fflush(file);
    kept_bytes[is_error].count = 0;
}

int32_t zjar_is_closed(int32_t is_error) {
    return closed[is_error];
}

void zjar_lost(int32_t is_error) {
    lost[is_error] = true;
}

// Whether something could not be written.
int32_t zjar_output_failed(int32_t is_error) {
    zjar_flush(is_error);
    return lost[is_error] || ferror(is_error != 0 ? stderr : stdout) != 0;
}

int32_t zjar_is_print_stream(const struct object *object) {
    return strcmp(object->type->name, "java/io/PrintStream") == 0;
}

void zjar_write_byte(int32_t is_error, int32_t byte) {
    if (closed[is_error]) {
        zjar_lost(is_error);
        return;
    }
    if (kept_bytes[is_error].count == sizeof kept_bytes[0].bytes) zjar_flush(is_error);
    kept_bytes[is_error].bytes[kept_bytes[is_error].count++] = (unsigned char)byte;
    if (byte == '\n') zjar_flush(is_error);
}

void zjar_write_bytes(int32_t is_error, const struct array *bytes, int32_t offset, int32_t count) {
    FILE *file = is_error != 0 ? stderr : stdout;
    zjar_flush(is_error);
    fwrite(bytes->elements + offset, 1, (size_t)count, file);
    fflush(file);
}

// How much comes without a wait: of a pipe or a terminal what is there, of a
// file the rest.
static int32_t available(int file) {
    struct stat status;
    int there;
    if (fstat(file, &status) != 0) return -2;
    if ((S_ISCHR(status.st_mode) || S_ISFIFO(status.st_mode) || S_ISSOCK(status.st_mode)) && ioctl(file, FIONREAD, &there) >= 0) return there;
    off_t at = lseek(file, 0, SEEK_CUR);
    if (at < 0) return -2;
    off_t end = S_ISREG(status.st_mode) ? status.st_size : lseek(file, 0, SEEK_END);
    if (end < 0 || lseek(file, at, SEEK_SET) < 0) return -2;
    return end < at ? 0 : end - at > INT32_MAX ? INT32_MAX : (int32_t)(end - at);
}

// Java waits for the other half when the text ends with the first half of a
// surrogate pair. If the program ends without more text, it is never written.
static struct text waiting[2];

static void print(bool is_error, const uint16_t *units, size_t length) {
    if (closed[is_error]) {
        zjar_lost(is_error);
        return;
    }
    struct text *text = &waiting[is_error];
    put(text, units, length);
    if (text->length == 0) return;
    uint16_t last = text->units[text->length - 1];
    bool half = last >= 0xD800 && last < 0xDC00;
    FILE *file = is_error ? stderr : stdout;
    if (text->length > half) zjar_flush(is_error);
    write_units(file, text->units, text->length - half);
    fflush(file);
    text->length = 0;
    if (half) put(text, &last, 1);
}

void zjar_write(int32_t is_error, const struct array *string, int32_t line) {
    zjar_text_string(string);
    if (line != 0) put_text(&written, "\n");
    print(is_error != 0, written.units, written.length);
    written.length = 0;
}

// Later text is lost, as in Java. Half a character that waits is not.
void zjar_close(int32_t is_error) {
    FILE *file = is_error != 0 ? stderr : stdout;
    zjar_flush(is_error);
    write_units(file, waiting[is_error].units, waiting[is_error].length);
    fflush(file);
    waiting[is_error].length = 0;
    closed[is_error] = true;
}

// Those without a count whose own references are not released yet.
static struct object *dying;

#ifdef ZJAR_REFERENCES
static void forget(struct object *object);
void zjar_free(struct object *object);
#endif

static void release(struct object *object) {
    if (object == NULL || --object->count != 0) return;
#ifdef ZJAR_REFERENCES
    if (object->type->refers != 0) forget(object);
#endif
    object->next = dying;
    dying = object;
}

extern const struct type *const zjar_string_type;

// The strings that `intern` can return: the constants, and those that it
// returned before. The latter stay until the program lets go of them.
struct interned {
    struct interned *next;
    struct array *string;
};
static struct interned **pool;
static size_t pool_size, pooled;
int32_t zjar_string_hash(const struct array *string);

static struct interned **place_in_pool(const struct array *string) {
    return &pool[(uint32_t)zjar_string_hash(string) % pool_size];
}

static void leave_pool(const struct array *string) {
    struct interned **at = place_in_pool(string);
    while ((*at)->string != string) at = &(*at)->next;
    struct interned *entry = *at;
    *at = entry->next;
    free(entry);
    pooled--;
}

#ifdef ZJAR_REFERENCES
#ifdef ZJAR_THREADS
static void announce(struct object *lock);
#endif

// The objects of java.lang.ref. Their fields are in the order of the sources.
struct reference_queue {
    struct object object;
    struct reference *head;
    struct object *lock;
};
struct reference {
    struct object object;
    // Without a count. Null once the object is freed.
    struct object *referent;
    // In the list of a queue.
    struct reference *next;
    // Null when it was put there.
    struct reference_queue *queue;
    // Among those whose referents have the same place in `referring`.
    struct reference *link;
    bool enqueued;
};
// Every one that has a referent, by the address of that.
static struct { struct reference **all; size_t size, count; } referring;

static struct reference **place_of_referent(const struct object *object) {
    return &referring.all[((uintptr_t)object >> 4) * 0x9E3779B97F4A7C15 >> 32 & (referring.size - 1)];
}

static void remember(struct reference *reference) {
    struct reference **at = place_of_referent(reference->referent);
    reference->link = *at;
    *at = reference;
}

static void more_references(void) {
    struct reference **old = referring.all;
    size_t size = referring.size;
    referring.size = size == 0 ? 64 : 2 * size;
    referring.all = calloc(referring.size, sizeof *referring.all);
    if (referring.all == NULL) out_of_memory();
    for (size_t i = 0; i < size; i++) {
        for (struct reference *reference = old[i], *next; reference != NULL; reference = next) {
            next = reference->link;
            remember(reference);
        }
    }
    free(old);
}

static void forget(struct object *object) {
    struct reference *reference = (struct reference *)object;
    if (reference->referent == NULL || is_constant(reference->referent)) return;
    struct reference **at = place_of_referent(reference->referent);
    while (*at != reference) at = &(*at)->link;
    *at = reference->link;
    referring.count--;
    reference->referent = NULL;
}

void zjar_store_referent(struct object **field, struct object *referent) {
    struct reference *reference = (struct reference *)(field - 2);
    forget(&reference->object);
    reference->referent = referent;
    if (referent == NULL || is_constant(referent)) return;
    if (referring.count++ == referring.size) more_references();
    remember(reference);
}

struct object *zjar_load_referent(struct object *const *field) {
    if (*field != NULL) (*field)->count++;
    return *field;
}

// Returns what loses a count then. Null if it has no queue or was in it.
static struct object *put_in_queue(struct reference *reference) {
    struct reference_queue *queue = reference->queue;
    if (queue == NULL) return NULL;
    reference->queue = NULL;
    reference->enqueued = true;
    reference->next = queue->head;
    reference->object.count++;
    queue->head = reference;
#ifdef ZJAR_THREADS
    announce(queue->lock);
#endif
    return &queue->object;
}

int32_t zjar_reference_enqueue(struct reference *reference) {
    struct object *queue = put_in_queue(reference);
    if (queue == NULL) return 0;
    if (--queue->count == 0) zjar_free(queue);
    return 1;
}

// Whether it was still there.
int32_t zjar_reference_take(struct reference_queue *queue, struct reference *reference) {
    struct reference **at = &queue->head;
    while (*at != NULL && *at != reference) at = &(*at)->next;
    if (*at == NULL) return 0;
    *at = reference->next;
    reference->next = NULL;
    reference->enqueued = false;
    reference->object.count--;
    return 1;
}

// Called when an object is freed.
static void clear_references(struct object *object) {
    if (referring.count == 0) return;
    struct reference **at = place_of_referent(object);
    while (*at != NULL) {
        struct reference *reference = *at;
        if (reference->referent != object) {
            at = &reference->link;
            continue;
        }
        *at = reference->link;
        referring.count--;
        reference->referent = NULL;
        release(put_in_queue(reference));
    }
}
#endif

// Whether objects can come from a stream or from a member that the program found
// by its name.
static bool streaming;

void zjar_stream_begins(void) {
    streaming = true;
}

void zjar_reflects(void) {
    streaming = true;
}

#ifdef ZJAR_CIRCLES
// What was seen, each with this in its count, which only one thread uses at a
// time. The runtime goes through it to the end.
enum { seen_bit = 60 };
static struct object **seen;
static size_t seen_count, seen_size;

static void see(struct object *object) {
    if (object == NULL || object->count >> seen_bit != 0) return;
    // Nothing goes on from there.
    if (object->type->reference_count == 0 && object->type->holds == NULL) return;
    if (seen_count == seen_size) {
        seen_size = seen_size == 0 ? 256 : 2 * seen_size;
        seen = realloc(seen, seen_size * sizeof *seen);
        if (seen == NULL) out_of_memory();
    }
    object->count += (int64_t)1 << seen_bit;
    seen[seen_count++] = object;
}

// The compiler cannot tell whether objects from a stream or from reflection get into
// a circle, which would keep them forever. So whatever could close one asks here: whether `into`
// is in what these lead to.
static void no_circle(struct object *into, struct object *const *objects, int32_t count) {
    if (!streaming || into == NULL) return;
    for (int32_t i = 0; i < count; i++) see(objects[i]);
    if (seen_count == 0) return;
    for (size_t i = 0; i < seen_count && into->count >> seen_bit == 0; i++) each_reference(seen[i], see);
    bool found = into->count >> seen_bit != 0;
    while (seen_count != 0) seen[--seen_count]->count -= (int64_t)1 << seen_bit;
    if (!found) return;
    fflush(stdout);
    fputs("zjar: not supported: a circle with objects from a stream or from reflection\n", stderr);
    exit(70);
}

void zjar_no_circle(struct object *into, struct object *object) {
    no_circle(into, &object, 1);
}
#endif

// Called when the last count is gone. What the object holds loses one each.
void zjar_free(struct object *object) {
#ifdef ZJAR_POOL
    // Most objects hold nothing, and nothing knows of them.
    const struct type *type = object->type;
    bool is_known = type == zjar_string_type && ((struct array *)object)->interned;
#ifdef ZJAR_REFERENCES
    is_known = is_known || referring.count != 0;
#endif
    if (type->reference_count == 0 && type->holds == NULL && !is_known) return deallocate(object);
#endif
#ifdef ZJAR_REFERENCES
    if (object->type->refers != 0) forget(object);
#endif
    object->next = NULL;
    dying = object;
    while (dying != NULL) {
        object = dying;
        dying = object->next;
        if (object->type == zjar_string_type && ((struct array *)object)->interned) leave_pool((struct array *)object);
#ifdef ZJAR_REFERENCES
        clear_references(object);
#endif
        each_reference(object, release);
#ifdef ZJAR_WEAK_FIELDS
        each_weak(object, release_weak);
        object->count = 0;
        release_weak(object);
#else
        deallocate(object);
#endif
    }
}

// How many static initializers are running. Counted only if nothing can catch
// what they throw.
int32_t zjar_initializing;

static void *allocate_or_exit(size_t size) {
    void *memory = allocate(size);
    if (memory == NULL) out_of_memory();
    return memory;
}

struct object *zjar_new_object(const struct type *type) {
    struct object *object = allocate_or_exit(type->size);
    object->type = type;
    object->count = 1;
    return object;
}

// Both have the same fields then.
struct object *zjar_clone_object(const struct object *object) {
    struct object *copy = zjar_new_object(object->type);
    memcpy(copy + 1, object + 1, object->type->size - sizeof(struct object));
    const struct type *type = object->type;
    for (int64_t i = 0; i < type->reference_count; i++) {
        struct object *held = *(struct object **)((char *)copy + type->references[i]);
        if (held != NULL) held->count++;
    }
#ifdef ZJAR_WEAK_FIELDS
    for (int64_t i = 0; i < type->weak_count; i++) {
        struct object *held = *(struct object **)((char *)copy + type->references[type->reference_count + i]);
        if (held != NULL && !is_constant(held)) front(held)->weak++;
    }
#endif
    return copy;
}

struct array *zjar_new_array(const struct type *type, int32_t length) {
    struct array *array = allocate_or_exit(sizeof(struct array) + (size_t)length * type->size);
    array->object.type = type;
    array->object.count = 1;
    array->length = length;
    return array;
}

// A string is laid out as an array of char, but its type is a class.
static struct array *new_string(size_t length) {
    if (length > INT32_MAX) out_of_memory();
    struct array *string = allocate_or_exit(sizeof(struct array) + length * sizeof(uint16_t));
    string->object.type = zjar_string_type;
    string->object.count = 1;
    string->length = (int32_t)length;
    return string;
}

static struct array *new_arrays(const struct type *type, const int32_t *sizes, int32_t count) {
    struct array *array = zjar_new_array(type, sizes[0]);
    if (count == 1) return array;
    for (int32_t i = 0; i < array->length; i++) {
        ((struct array **)array->elements)[i] = new_arrays(type->component, sizes + 1, count - 1);
    }
    return array;
}

// `multianewarray`: the sizes of the first `count` dimensions follow, as
// int32_t. None is negative.
struct array *zjar_new_arrays(const struct type *type, int32_t count, ...) {
    int32_t sizes[255];
    va_list list;
    va_start(list, count);
    for (int32_t i = 0; i < count; i++) sizes[i] = va_arg(list, int32_t);
    va_end(list);
    return new_arrays(type, sizes, count);
}

// What the runtime throws, in the order of `library.Thrown`.
enum thrown {
    arithmetic,
    null_pointer,
    array_index,
    string_index,
    array_store,
    class_cast,
    negative_size,
    monitor_state,
    stack_overflow,
    initializer,
    no_class,
};
extern const struct type *const zjar_thrown_types[];

// The fields that library.zig gives to java.lang.Throwable.
struct throwable {
    struct object object;
    struct array *message;
    struct throwable *cause;
    // A cause was given, which can be null.
    bool has_cause;
    bool unsuppressing;
    // It never gets a trace.
    bool untraced;
    // Java makes the message only for those who ask.
    bool computed;
    struct suppressed *first, *last;
    // Where `fillInStackTrace` ran last: for each method the index into
    // `zjar_frames` above the 32 bits of the line, which is -1 if unknown.
    struct array *trace;
    // The same as objects, or what `setStackTrace` got.
    struct array *elements;
};

// A `StringBuilder` or `StringBuffer`. The string is no other object's, and longer than `count`
// if there is room for more.
struct builder {
    struct object object;
    struct array *units;
    int32_t count;
};
_Static_assert(offsetof(struct builder, units) == 16, "llvm_emit.zig");
_Static_assert(offsetof(struct builder, count) == 24, "llvm_emit.zig");

struct suppressed {
    struct object object;
    struct throwable *exception;
    struct suppressed *next;
};

static bool is_a(const struct object *object, const char *class_name) {
    for (const struct type *type = object->type; type != NULL; type = type->super) {
        if (strcmp(type->name, class_name) == 0) return true;
    }
    return false;
}

// As Java prints the name of a class.
static void put_name(struct text *text, const char *name) {
    size_t from = text->length;
    put_text(text, name);
    for (; from < text->length; from++) {
        if (text->units[from] == '/') text->units[from] = '.';
    }
}

// As `Throwable.toString`.
static void put_exception(struct text *text, const struct throwable *exception) {
    put_name(text, exception->object.type->name);
    if (exception->message == NULL) return;
    put_text(text, ": ");
    put_string(text, exception->message);
}

// Makes a string with a count of one. Frees the text.
static struct array *string_of(struct text *text) {
    struct array *string = new_string(text->length);
    if (text->length != 0) memcpy(string->elements, text->units, text->length * sizeof *text->units);
    free(text->units);
    return string;
}

// Of a method, in modified UTF-8. `file` is null if the class does not name it.
struct frame {
    const char *class_name, *method, *file;
};
extern const struct frame zjar_frames[];

// What LLVM knows of each call with an operand bundle (its stack map format,
// version 3): where it returns to, and the methods that run there, with those
// that it inlined.
struct records {
    uint8_t version, reserved[3];
    uint32_t function_count, large_count, record_count;
    struct function {
        uint64_t address, stack_size, record_count;
    } functions[];
};
struct record {
    uint64_t id;
    uint32_t offset;
    uint16_t flags, count;
    struct place {
        uint8_t kind, reserved;
        uint16_t size, reg, reserved_too;
        // Of kind 4 the value, of kind 5 the index of one in 64 bits.
        int32_t value;
    } places[];
};
_Static_assert(sizeof(struct place) == 12, "stack map format");
extern const struct records *const zjar_maps;

// By the address that they return to, from `slot_of` on.
static struct {
    struct found {
        uint64_t address;
        const struct record *record;
    } *all;
    size_t size;
} calls;

static size_t slot_of(uint64_t address) {
    // No two instructions are at the same place in 4 bytes.
    size_t at = (size_t)((address >> 2) * UINT64_C(0x9E3779B97F4A7C15) >> 32) & (calls.size - 1);
    while (calls.all[at].record != NULL && calls.all[at].address != address) at = (at + 1) & (calls.size - 1);
    return at;
}

static const char *aligned(const char *at) {
    return at + (-(uintptr_t)at & 7);
}

static void read_records(void) {
    calls.size = 16;
    while (calls.size < 2 * (size_t)zjar_maps->record_count) calls.size *= 2;
    calls.all = calloc(calls.size, sizeof *calls.all);
    if (calls.all == NULL) out_of_memory();
    const struct function *function = zjar_maps->functions;
    const struct function *end = function + zjar_maps->function_count;
    const char *at = (const char *)end + zjar_maps->large_count * sizeof(uint64_t);
    for (; function < end; function++) {
        for (uint64_t i = 0; i < function->record_count; i++) {
            const struct record *record = (const struct record *)at;
            size_t slot = slot_of(function->address + record->offset);
            calls.all[slot] = (struct found){function->address + record->offset, record};
            // Two bytes, and the number of registers in use, of 4 bytes each.
            const uint16_t *after = (const uint16_t *)aligned((const char *)(record->places + record->count));
            at = aligned((const char *)(after + 2) + 4 * (size_t)after[1]);
        }
    }
}

static int32_t value_of(const struct place *place) {
    if (place->kind == 4) return place->value;
    const uint64_t *values = (const uint64_t *)(zjar_maps->functions + zjar_maps->function_count);
    return (int32_t)values[place->value];
}

// As many as Java keeps.
enum { most_frames = 1024 };
static const struct type trace_type = {.name = "long[]", .size = sizeof(int64_t)};

static struct array *trace_from(void *const *frame, const struct throwable *exception, bool outside, int32_t limit);

// Where the program is now, without the methods that make the exception. If an
// initializer failed and nothing can catch that, `outside` leaves it out too.
static struct array *trace_for(const struct throwable *exception, bool outside) {
    return trace_from(__builtin_frame_address(0), exception, outside, most_frames);
}

// The same from this place on a stack, and with all methods if there is no
// exception.
static struct array *trace_from(void *const *frame, const struct throwable *exception, bool outside, int32_t limit) {
    static int64_t *frames;
    static int32_t room;
    int32_t count = 0;
    enum { filling, constructing, running } skipped = exception == NULL ? running : filling;
    if (calls.all == NULL) read_records();
    // On arm64 each frame starts with the address of the one before, and then
    // the address to return to.
    for (; frame != NULL; frame = *frame) {
        const struct record *record = calls.all[slot_of((uint64_t)frame[1])].record;
        if (record == NULL) continue;
        // The first three places are LLVM's own. The method of the call is last.
        for (uint16_t at = record->count; at > 3 && count < limit; at -= 2) {
            int32_t method = value_of(&record->places[at - 2]), line = value_of(&record->places[at - 1]);
            const struct frame *of = &zjar_frames[method];
            if (outside) {
                outside = strcmp(of->method, "<clinit>") != 0;
                continue;
            }
            if (skipped == filling && !(strcmp(of->method, "fillInStackTrace") == 0 && is_a(&exception->object, of->class_name))) skipped = constructing;
            if (skipped == constructing && !(strcmp(of->method, "<init>") == 0 && is_a(&exception->object, of->class_name))) skipped = running;
            if (skipped != running) continue;
            if (count == room) {
                room = room == 0 ? most_frames : room * 2;
                frames = realloc(frames, (size_t)room * sizeof *frames);
                if (frames == NULL) out_of_memory();
            }
            frames[count++] = (int64_t)((uint64_t)method << 32 | (uint32_t)line);
        }
    }
    struct array *trace = zjar_new_array(&trace_type, count);
    if (count != 0) memcpy(trace->elements, frames, (size_t)count * sizeof *frames);
    return trace;
}

static void drop(struct object *object) {
    if (object != NULL && --object->count == 0) zjar_free(object);
}

void zjar_fill_in(struct throwable *exception) {
    if (exception->untraced) return;
    drop((struct object *)exception->trace);
    drop((struct object *)exception->elements);
    exception->elements = NULL;
    exception->trace = trace_for(exception, false);
}

int32_t zjar_trace_depth(const struct throwable *exception) {
    return exception->trace == NULL ? 0 : exception->trace->length;
}

static int64_t frame_at(const struct array *trace, int32_t index) {
    return ((const int64_t *)trace->elements)[index];
}

int32_t zjar_trace_line(const struct throwable *exception, int32_t index) {
    return (int32_t)frame_at(exception->trace, index);
}

struct array *zjar_string_intern(struct array *string);

extern const int64_t zjar_package_count;
struct package {
    const char *name, *module;
};
extern const struct package zjar_packages[];

// The module of the class, or of what an array holds. Null is the unnamed one.
static const char *module_of(const char *name) {
    if (name[0] == '[') {
        while (*name == '[') name++;
        if (*name++ != 'L') return "java.base";
    }
    if (strncmp(name, "java/util/logging/", strlen("java/util/logging/")) == 0) return "java.logging";
    // A program may have classes of its own in other packages of `javax` and `com.sun`.
    static const char *const base[] = {"java/", "javax/crypto/", "javax/net/", "javax/security/auth/", "sun/", "com/sun/crypto/provider/"};
    for (size_t i = 0; i < sizeof base / sizeof *base; i++) {
        if (strncmp(name, base[i], strlen(base[i])) == 0) return "java.base";
    }
    const char *end = strrchr(name, '/');
    size_t size = end == NULL ? 0 : (size_t)(end - name);
    for (int64_t i = 0; i < zjar_package_count; i++) {
        const char *package = zjar_packages[i].name;
        if (strncmp(package, name, size) == 0 && package[size] == 0) return zjar_packages[i].module;
    }
    return NULL;
}

// What Java's `toString` leaves out for it: 2 is the version of a module of Java,
// 1 the name of the class loader of all others.
int32_t zjar_trace_format(const struct throwable *exception, int32_t index) {
    const char *module = module_of(zjar_frames[frame_at(exception->trace, index) >> 32].class_name);
    return module != NULL && strncmp(module, "java.", strlen("java.")) == 0 ? 2 : 1;
}

// The name of the class, the method or the file, the name or the version of the
// module, or the name of the class loader. As in Java, equal ones are one string.
struct array *zjar_trace_name(const struct throwable *exception, int32_t index, int32_t which) {
    const struct frame *frame = &zjar_frames[frame_at(exception->trace, index) >> 32];
    struct text text = {0};
    if (which == 0) put_name(&text, frame->class_name);
    else if (which == 1) put_text(&text, frame->method);
    else if (which == 2) {
        if (frame->file == NULL) return NULL;
        put_text(&text, frame->file);
    } else if (which == 5 || (which == 4 && zjar_trace_format(exception, index) == 2)) {
        const bool own = zjar_trace_format(exception, index) == 2;
        if (own && which == 5) return NULL;
        // The value of `java.version` in SystemValues.java.
        put_text(&text, own ? "17" : "app");
    } else {
        // No name has an `@`.
        const char *module = module_of(frame->class_name), *version = module == NULL ? NULL : strchr(module, '@');
        if (which == 4 ? version == NULL : module == NULL) return NULL;
        put_text(&text, which == 4 ? version + 1 : module);
        for (size_t i = 0; which == 3 && i < text.length; i++) {
            if (text.units[i] == '@') text.length = i;
        }
    }
    struct array *name = string_of(&text), *known = zjar_string_intern(name);
    drop(&name->object);
    return known;
}

// Two methods with one name can share a line. A class has one file.
static bool same_frame(int64_t a, int64_t b) {
    const struct frame *one = &zjar_frames[a >> 32], *other = &zjar_frames[b >> 32];
    if ((int32_t)a != (int32_t)b) return false;
    return strcmp(one->class_name, other->class_name) == 0 && strcmp(one->method, other->method) == 0;
}

// The lines of a trace, each after a line break. The last ones that are also in
// the trace of what the exception is the cause of are only counted.
static void put_trace(struct text *text, const struct array *trace, const struct array *above) {
    int32_t count = trace == NULL ? 0 : trace->length, common = 0;
    if (above != NULL) {
        while (common < count && common < above->length && same_frame(frame_at(trace, count - 1 - common), frame_at(above, above->length - 1 - common))) common++;
    }
    for (int32_t i = 0; i < count - common; i++) {
        const struct frame *frame = &zjar_frames[frame_at(trace, i) >> 32];
        int32_t line = (int32_t)frame_at(trace, i);
        put_text(text, "\n\tat ");
        const char *module = module_of(frame->class_name);
        if (module != NULL) {
            put_text(text, module);
            put_text(text, "/");
        }
        put_name(text, frame->class_name);
        put_text(text, ".");
        put_text(text, frame->method);
        put_text(text, "(");
        put_text(text, frame->file == NULL ? "Unknown Source" : frame->file);
        if (frame->file != NULL && line >= 0) {
            put_text(text, ":");
            put_long(text, line);
        }
        put_text(text, ")");
    }
    if (common == 0) return;
    put_text(text, "\n\t... ");
    put_long(text, common);
    put_text(text, " more");
}

struct array *zjar_error_text(void) {
    struct text text = {0};
    put_text(&text, strerror(errno));
    return string_of(&text);
}

int32_t zjar_same(const struct object *object, const struct object *other) {
    return object == other;
}

// No object moves.
int32_t zjar_identity_hash(const struct object *object) {
    return (int32_t)((uintptr_t)object >> 4 & INT32_MAX);
}

// As `Object.toString`, for the result of `hashCode`.
struct array *zjar_object_text(const struct object *object, int32_t hash) {
    char digits[10];
    struct text text = {0};
    put_name(&text, object->type->name);
    snprintf(digits, sizeof digits, "@%x", (unsigned)hash);
    put_text(&text, digits);
    return string_of(&text);
}

static void retain(struct object *object) {
    if (object != NULL) object->count++;
}

// An object of `Class`, as emitClassObjects in llvm_emit.zig writes it.
struct class {
    struct object object;
    const void *names_and_classes[8];
    // Null in a program that cannot ask.
    const struct {
        int64_t modifiers;
        struct object *classes[];
    } *links;
    // The answers of `class_questions` in library.zig, and then the module.
    uint32_t flags;
    int32_t number;
};

struct object *zjar_class_link(const struct class *class, int32_t place) {
    struct object *link = class->links->classes[place];
    retain(link);
    return link;
}

int32_t zjar_class_modifiers(const struct class *class) {
    return (int32_t)class->links->modifiers;
}

int32_t zjar_class_module(const struct class *class) {
    return (int32_t)(class->flags >> 10);
}

struct array *zjar_copy_range(const struct array *array, int32_t from, int32_t to);

struct array *zjar_clone_array(const struct array *array) {
    return zjar_copy_range(array, 0, array->length);
}

static const struct type *enum_of(const struct object *constant) {
    const struct type *type = constant->type;
    // A constant with a body has a class of its own. The class of all constants
    // is right below java.lang.Enum.
    while (type->super->super->super != NULL) type = type->super;
    return type;
}

int32_t zjar_same_enum(const struct object *constant, const struct object *other) {
    return enum_of(constant) == enum_of(other);
}

struct array *zjar_string_of_chars(const struct array *chars) {
    struct array *string = new_string((size_t)chars->length);
    memcpy(string->elements, chars->elements, (size_t)chars->length * sizeof(uint16_t));
    return string;
}

struct array *zjar_there(struct array *string) {
    string->object.count++;
    return string;
}

// The same for an exception with this message.
static struct throwable *made(enum thrown which, struct text *message) {
    struct throwable *exception = (struct throwable *)zjar_new_object(zjar_thrown_types[which]);
    if (message != NULL) exception->message = string_of(message);
    exception->has_cause = which == initializer;
    exception->trace = trace_for(exception, false);
    return exception;
}

struct throwable *zjar_throw_div_by_zero(void) {
    struct text text = {0};
    put_text(&text, "/ by zero");
    return made(arithmetic, &text);
}

struct throwable *zjar_throw_null(const char *message) {
    struct text text = {0};
    put_text(&text, message);
    // The generated code of a lambda has no message to give.
    struct throwable *exception = made(null_pointer, *message == '\0' ? NULL : &text);
    exception->computed = true;
    return exception;
}

struct throwable *zjar_throw_element(const struct array *array, int32_t index, const char *message) {
    if (array == NULL) return zjar_throw_null(message);
    struct text text = {0};
    put_text(&text, "Index ");
    put_long(&text, index);
    put_text(&text, " out of bounds for length ");
    put_long(&text, array->length);
    return made(array_index, &text);
}

struct throwable *zjar_throw_size(int32_t size) {
    struct text text = {0};
    put_long(&text, size);
    return made(negative_size, &text);
}

// How much of a stack is for the functions that do not look at the limit, as
// those that make and print an exception.
enum { stack_reserve = 1 << 20 };
// A method that can call itself throws when the stack pointer is below this.
uintptr_t zjar_stack_limit;

// Where a signal goes that ends the program, when it has shutdown hooks.
static int signal_pipe[2];
static volatile bool has_listener;

// The terminal as it was before the program asked for a password.
static struct termios shown_console;
static volatile bool is_console_silent;

static void restore_console(void) {
    if (is_console_silent) tcsetattr(STDIN_FILENO, TCSANOW, &shown_console);
}

#ifdef ZJAR_THREADS
#include "threads.c"
#else
struct thread;
static struct thread *leave_turn(void) { return NULL; }
static void enter_turn(struct thread *self) { (void)self; }

// The objects that the only thread has locked, each once for each time. They
// have a count, so that no other object gets the address of one.
static struct {
    struct object **objects;
    size_t count, size;
} locked;

void zjar_lock(struct object *object) {
    if (locked.count == locked.size) {
        locked.size = locked.size == 0 ? 16 : 2 * locked.size;
        locked.objects = realloc(locked.objects, locked.size * sizeof(struct object *));
        if (locked.objects == NULL) out_of_memory();
    }
    object->count++;
    locked.objects[locked.count++] = object;
}

// The place of the last lock of this object, or `locked.count`.
static size_t lock_of(const struct object *object) {
    for (size_t i = locked.count; i > 0; i--) {
        if (locked.objects[i - 1] == object) return i - 1;
    }
    return locked.count;
}

bool zjar_is_not_locked(const struct object *object) {
    return lock_of(object) == locked.count;
}

// The caller has a count of its own.
void zjar_unlock(struct object *object) {
    size_t at = lock_of(object);
    locked.count--;
    memmove(locked.objects + at, locked.objects + at + 1, (locked.count - at) * sizeof(struct object *));
    object->count--;
}
#endif

// All methods that run now, however many, without those of the library.
// Returns whether this is the first thread.
int32_t zjar_walk(struct throwable *into) {
    drop((struct object *)into->trace);
    drop((struct object *)into->elements);
    into->elements = NULL;
    into->trace = trace_from(__builtin_frame_address(0), NULL, false, INT32_MAX);
#ifdef ZJAR_THREADS
    return current == &first_thread;
#else
    return true;
#endif
}

struct throwable *zjar_throw_not_locked(const struct object *object) {
    (void)object;
    return made(monitor_state, NULL);
}

struct throwable *zjar_throw_too_deep(void) {
    return made(stack_overflow, NULL);
}

struct throwable *zjar_throw_store(const struct object *object) {
    struct text text = {0};
    put_name(&text, object->type->name);
    return made(array_store, &text);
}

static void put_module(struct text *text, const char *module) {
    put_text(text, module == NULL ? "unnamed module" : "module ");
    if (module != NULL) put_text(text, module);
    put_text(text, module != NULL && (strcmp(module, "java.base") == 0 || strcmp(module, "java.logging") == 0) ? " of loader 'bootstrap'" : " of loader 'app'");
}

struct throwable *zjar_throw_cast(const struct object *object, const char *target) {
    const char *name = object->type->name;
    const char *from = module_of(name), *to = module_of(target);
    struct text text = {0};
    put_text(&text, "class ");
    put_name(&text, name);
    put_text(&text, " cannot be cast to class ");
    put_name(&text, target);
    put_text(&text, " (");
    put_name(&text, name);
    if (from == to || (from != NULL && to != NULL && strcmp(from, to) == 0)) {
        put_text(&text, " and ");
        put_name(&text, target);
        put_text(&text, " are in ");
        put_module(&text, from);
    } else {
        put_text(&text, " is in ");
        put_module(&text, from);
        put_text(&text, "; ");
        put_name(&text, target);
        put_text(&text, " is in ");
        put_module(&text, to);
    }
    put_text(&text, ")");
    return made(class_cast, &text);
}

// Java names the index in another way when it keeps the characters of the
// string in two bytes each, which it does if one of them needs that.
struct throwable *zjar_throw_char_at(const struct array *string, int32_t index) {
    bool wide = false;
    for (int32_t i = 0; i < string->length; i++) wide |= units_of(string)[i] > 0xFF;
    struct text text = {0};
    put_text(&text, wide ? "index " : "String index out of range: ");
    put_long(&text, index);
    if (wide) {
        put_text(&text, ", length ");
        put_long(&text, string->length);
    }
    return made(string_index, &text);
}

struct throwable *zjar_throw_range(int32_t begin, int32_t end, int32_t length) {
    struct text text = {0};
    put_text(&text, "begin ");
    put_long(&text, begin);
    put_text(&text, ", end ");
    put_long(&text, end);
    put_text(&text, ", length ");
    put_long(&text, length);
    return made(string_index, &text);
}

static void put_start(struct text *text, int32_t start, int32_t end, int32_t length) {
    put_text(text, "start ");
    put_long(text, start);
    put_text(text, ", end ");
    put_long(text, end);
    put_text(text, ", length ");
    put_long(text, length);
}

struct throwable *zjar_throw_start(int32_t start, int32_t end, int32_t length) {
    struct text text = {0};
    put_start(&text, start, end, length);
    return made(string_index, &text);
}

struct throwable *zjar_throw_place(int32_t offset, int32_t length) {
    struct text text = {0};
    put_text(&text, "offset ");
    put_long(&text, offset);
    put_text(&text, ", length ");
    put_long(&text, length);
    return made(string_index, &text);
}

int32_t zjar_has_no_index(int32_t index, int32_t length) {
    return index < 0 || index >= length;
}

bool zjar_is_no_index(int32_t index, int32_t length) {
    return zjar_has_no_index(index, length);
}

struct throwable *zjar_throw_at(int32_t index, int32_t length) {
    struct text text = {0};
    put_text(&text, "index ");
    put_long(&text, index);
    put_text(&text, ", length ");
    put_long(&text, length);
    return made(string_index, &text);
}

struct throwable *zjar_throw_index(const struct builder *builder, int32_t index) {
    return zjar_throw_at(index, builder->count);
}

struct throwable *zjar_throw_part(int32_t offset, int32_t count, int32_t length) {
    struct text text = {0};
    put_text(&text, "offset ");
    put_long(&text, offset);
    put_text(&text, ", count ");
    put_long(&text, count);
    put_text(&text, ", length ");
    put_long(&text, length);
    return made(string_index, &text);
}

// The null is the argument. The message names a variable of the Java library.
struct throwable *zjar_throw_missing(const struct object *argument, const struct array *message) {
    (void)argument;
    struct text text = {0};
    put_string(&text, message);
    struct throwable *exception = made(null_pointer, &text);
    exception->computed = true;
    return exception;
}

struct throwable *zjar_throw_join(const struct array *delimiter, const struct array *strings) {
    (void)strings;
    return zjar_throw_null(delimiter == NULL && strings->length > 1
        ? "Cannot invoke \"String.length()\" because \"delimiter\" is null"
        : "Cannot invoke \"String.length()\" because \"el\" is null");
}

struct throwable *zjar_throw_compare(const struct array *string, const struct array *other) {
    (void)string, (void)other;
    return zjar_throw_null("Cannot read field \"value\" because \"anotherString\" is null");
}

struct throwable *zjar_throw_no_value(const struct array *chars) {
    (void)chars;
    return zjar_throw_null("Cannot read the array length because \"value\" is null");
}

struct throwable *zjar_throw_no_buffer(const struct array *chars) {
    (void)chars;
    return zjar_throw_null("Cannot read the array length because \"cbuf\" is null");
}

struct throwable *zjar_throw_no_text(const struct array *string) {
    (void)string;
    return zjar_throw_null("Cannot invoke \"String.length()\" because \"str\" is null");
}

struct throwable *zjar_throw_concat(const struct array *string, const struct array *other) {
    (void)string, (void)other;
    return zjar_throw_null("Cannot invoke \"String.isEmpty()\" because \"str\" is null");
}

// The methods of library.zig that are not bytecode. They borrow their
// arguments, and a result that is an object has a count for the caller.

int32_t zjar_string_equals(const struct array *string, const struct array *other) {
    if (other == NULL || other->object.type != string->object.type || other->length != string->length) return 0;
    return memcmp(string->elements, other->elements, (size_t)string->length * sizeof(uint16_t)) == 0;
}

int32_t zjar_string_hash(const struct array *string) {
    uint32_t hash = 0;
    for (int32_t i = 0; i < string->length; i++) hash = 31 * hash + units_of(string)[i];
    return (int32_t)hash;
}

static int32_t compared(const uint16_t *a, int32_t a_length, const uint16_t *b, int32_t b_length) {
    int32_t i = 0, both = a_length < b_length ? a_length : b_length;
    // Four at a time as long as they are the same.
    for (uint64_t in_a, in_b; i + 4 <= both; i += 4) {
        memcpy(&in_a, a + i, sizeof in_a);
        memcpy(&in_b, b + i, sizeof in_b);
        if (in_a != in_b) break;
    }
    for (; i < both; i++) {
        if (a[i] != b[i]) return a[i] - b[i];
    }
    return a_length - b_length;
}

int32_t zjar_string_compare(const struct array *string, const struct array *other) {
    return compared(units_of(string), string->length, units_of(other), other->length);
}

struct array *zjar_string_concat(struct array *string, const struct array *other) {
    if (other->length == 0) {
        string->object.count++;
        return string;
    }
    struct array *both = new_string((size_t)string->length + (size_t)other->length);
    memcpy(both->elements, string->elements, (size_t)string->length * sizeof(uint16_t));
    memcpy(both->elements + (size_t)string->length * sizeof(uint16_t), other->elements, (size_t)other->length * sizeof(uint16_t));
    return both;
}

static struct array *kept(struct array *string) {
    string->object.count++;
    return string;
}

static void enter_pool(struct array *string) {
    if (pooled == pool_size) {
        struct interned **old = pool;
        size_t old_size = pool_size;
        pool_size = pool_size == 0 ? 64 : 2 * pool_size;
        pool = calloc(pool_size, sizeof(struct interned *));
        if (pool == NULL) out_of_memory();
        for (size_t i = 0; i < old_size; i++) {
            while (old[i] != NULL) {
                struct interned *entry = old[i];
                old[i] = entry->next;
                struct interned **at = place_in_pool(entry->string);
                entry->next = *at;
                *at = entry;
            }
        }
        free(old);
    }
    struct interned *entry = malloc(sizeof *entry);
    if (entry == NULL) out_of_memory();
    struct interned **at = place_in_pool(string);
    *entry = (struct interned){.next = *at, .string = string};
    *at = entry;
    pooled++;
}

extern struct array *const zjar_constants[];
extern const int64_t zjar_constant_strings;

struct array *zjar_string_intern(struct array *string) {
    if (pool == NULL) {
        for (int64_t i = 0; i < zjar_constant_strings; i++) enter_pool(zjar_constants[i]);
    }
    for (struct interned *entry = pool == NULL ? NULL : *place_in_pool(string); entry != NULL; entry = entry->next) {
        if (zjar_string_equals(entry->string, string)) return kept(entry->string);
    }
    enter_pool(string);
    string->interned = true;
    return kept(string);
}

static struct array *string_from(const uint16_t *units, size_t length) {
    struct array *string = new_string(length);
    if (length != 0) memcpy(string->elements, units, length * sizeof *units);
    return string;
}

// `empty` is the constant "". The part is inside the string.
struct array *zjar_string_cut(struct array *string, int32_t begin, int32_t end, struct array *empty) {
    if (begin == 0 && end == string->length) return kept(string);
    if (begin == end) return kept(empty);
    return string_from(units_of(string) + begin, (size_t)(end - begin));
}

// As `Character.isWhitespace` of Java 17. No surrogate is part of a space.
static bool is_space(uint16_t unit) {
    return (unit >= 0x9 && unit <= 0xD) || (unit >= 0x1C && unit <= 0x20) || unit == 0x1680
        || (unit >= 0x2000 && unit <= 0x200A && unit != 0x2007) || unit == 0x2028 || unit == 0x2029
        || unit == 0x205F || unit == 0x3000;
}

int32_t zjar_string_is_blank(const struct array *string) {
    int32_t i = 0;
    while (i < string->length && is_space(units_of(string)[i])) i++;
    return i == string->length;
}

struct array *zjar_string_strip(struct array *string, int32_t ends, struct array *empty) {
    const uint16_t *units = units_of(string);
    int32_t begin = 0, end = string->length;
    if (ends == 0) {
        while (begin < end && units[begin] <= ' ') begin++;
        while (begin < end && units[end - 1] <= ' ') end--;
        return zjar_string_cut(string, begin, end, empty);
    }
    // Only `strip` returns the constant for another empty string.
    if (ends == 3 && end == 0) return kept(empty);
    if (ends & 1) while (begin < end && is_space(units[begin])) begin++;
    if (ends & 2) while (begin < end && is_space(units[end - 1])) end--;
    return zjar_string_cut(string, begin, end, empty);
}

int32_t zjar_string_matches(const struct array *string, int32_t at, const struct array *other, int32_t from, int32_t length) {
    if (at < 0 || from < 0 || at > (int64_t)string->length - length || from > (int64_t)other->length - length) return 0;
    return length <= 0 || memcmp(units_of(string) + at, units_of(other) + from, (size_t)length * sizeof(uint16_t)) == 0;
}

int32_t zjar_string_starts(const struct array *string, const struct array *prefix, int32_t at) {
    return zjar_string_matches(string, at, prefix, 0, prefix->length);
}

static bool is_high(int32_t unit) {
    return (unit & 0xFC00) == 0xD800;
}

static bool is_low(int32_t unit) {
    return (unit & 0xFC00) == 0xDC00;
}

static int32_t both_of(int32_t high, int32_t low) {
    return 0x10000 + ((high & 0x3FF) << 10) + (low & 0x3FF);
}

// The character that starts, or that ends before, this index.
static int32_t character_at(const uint16_t *units, int32_t at, int32_t end) {
    return is_high(units[at]) && at + 1 < end && is_low(units[at + 1]) ? both_of(units[at], units[at + 1]) : units[at];
}

static int32_t character_before(const uint16_t *units, int32_t at, int32_t begin) {
    return is_low(units[at - 1]) && at - 1 > begin && is_high(units[at - 2]) ? both_of(units[at - 2], units[at - 1]) : units[at - 1];
}

static int32_t size_of(int32_t character) {
    return character > 0xFFFF ? 2 : 1;
}

// The next four are for a string, the units of a builder and an array.
int32_t zjar_character_from(const struct array *units, int32_t at, int32_t end) {
    return character_at(units_of(units), at, end);
}

int32_t zjar_character_until(const struct array *units, int32_t at, int32_t begin) {
    return character_before(units_of(units), at, begin);
}

int32_t zjar_count_characters(const struct array *units, int32_t begin, int32_t end) {
    int32_t count = 0;
    for (int32_t i = begin; i < end; i += size_of(character_at(units_of(units), i, end))) count++;
    return count;
}

// The place that is so many characters after this one, or before it if the
// number is negative. -1 if there are not so many.
int32_t zjar_move_characters(const struct array *units, int32_t begin, int32_t end, int32_t at, int32_t by) {
    for (; by > 0 && at < end; by--) at += size_of(character_at(units_of(units), at, end));
    for (; by < 0 && at > begin; by++) at -= size_of(character_before(units_of(units), at, begin));
    return by == 0 ? at : -1;
}

int32_t zjar_is_high(int32_t unit) {
    return is_high(unit);
}

int32_t zjar_is_low(int32_t unit) {
    return is_low(unit);
}

int32_t zjar_is_half(int32_t unit) {
    return is_high(unit) || is_low(unit);
}

int32_t zjar_is_pair(int32_t high, int32_t low) {
    return is_high(high) && is_low(low);
}

// Java asks for no pair here, so units that are none give a number too.
int32_t zjar_both_of(int32_t high, int32_t low) {
    return (high << 10) + low + 0x10000 - (0xD800 << 10) - 0xDC00;
}

int32_t zjar_size_of(int32_t character) {
    return size_of(character);
}

int32_t zjar_is_one_unit(int32_t character) {
    return (uint32_t)character <= 0xFFFF;
}

int32_t zjar_is_two_units(int32_t character) {
    return character > 0xFFFF && character <= 0x10FFFF;
}

// As in Java, any number gives some unit.
int32_t zjar_high_of(int32_t character) {
    return (uint16_t)(((uint32_t)character >> 10) + 0xD800 - (0x10000 >> 10));
}

int32_t zjar_low_of(int32_t character) {
    return 0xDC00 | (character & 0x3FF);
}

// A character above U+FFFF is a pair of units. Any other number is in no string.
static int32_t units_for(int32_t character, uint16_t units[2]) {
    if (character < 0 || character > 0x10FFFF) return 0;
    if (character <= 0xFFFF) {
        units[0] = (uint16_t)character;
        return 1;
    }
    units[0] = (uint16_t)zjar_high_of(character);
    units[1] = (uint16_t)zjar_low_of(character);
    return 2;
}

// The first of the places from `from` up to `end` where the units are, or -1.
static int32_t first_of(const uint16_t *string, int32_t from, int32_t end, const uint16_t *units, int32_t count) {
    for (int32_t i = from; i <= end - count; i++) {
        if (string[i] == units[0] && memcmp(string + i, units, (size_t)count * sizeof *units) == 0) return i;
    }
    return -1;
}

static int32_t last_of(const uint16_t *string, int32_t from, const uint16_t *units, int32_t count) {
    for (int32_t i = from; i >= 0; i--) {
        if (string[i] == units[0] && memcmp(string + i, units, (size_t)count * sizeof *units) == 0) return i;
    }
    return -1;
}

int32_t zjar_string_find(const struct array *string, int32_t character, int32_t from) {
    uint16_t units[2];
    int32_t count = units_for(character, units);
    return count == 0 ? -1 : first_of(units_of(string), from < 0 ? 0 : from, string->length, units, count);
}

int32_t zjar_string_find_last(const struct array *string, int32_t character, int32_t from) {
    uint16_t units[2];
    int32_t count = units_for(character, units), most = string->length - count;
    return count == 0 ? -1 : last_of(units_of(string), from < most ? from : most, units, count);
}

static int32_t index_in(const uint16_t *units, int32_t length, const struct array *other, int32_t from) {
    if (from < 0) from = 0;
    if (from > length) from = length;
    return other->length == 0 ? from : first_of(units, from, length, units_of(other), other->length);
}

int32_t zjar_string_index(const struct array *string, const struct array *other, int32_t from) {
    return index_in(units_of(string), string->length, other, from);
}

static int32_t last_index_in(const uint16_t *units, int32_t length, const struct array *other, int32_t from) {
    int32_t most = length - other->length;
    if (from > most) from = most;
    if (from < 0) return -1;
    return other->length == 0 ? from : last_of(units, from, units_of(other), other->length);
}

int32_t zjar_string_last_index(const struct array *string, const struct array *other, int32_t from) {
    return last_index_in(units_of(string), string->length, other, from);
}

struct array *zjar_string_replace_char(struct array *string, int32_t old, int32_t new) {
    uint16_t unit = (uint16_t)old;
    int32_t i = old == new ? -1 : first_of(units_of(string), 0, string->length, &unit, 1);
    if (i < 0) return kept(string);
    struct array *result = string_from(units_of(string), (size_t)string->length);
    uint16_t *units = (uint16_t *)result->elements;
    for (; i < result->length; i++) {
        if (units[i] == unit) units[i] = (uint16_t)new;
    }
    return result;
}

struct array *zjar_string_replace(struct array *string, const struct array *target, const struct array *with, struct array *empty) {
    const uint16_t *units = units_of(string);
    if (target->length == 1 && with->length == 1) return zjar_string_replace_char(string, units_of(target)[0], units_of(with)[0]);
    int32_t end = string->length, step = target->length;
    // An empty target is before each unit and at the end.
    int32_t at = step == 0 ? 0 : first_of(units, 0, end, units_of(target), step);
    if (at < 0) return kept(string);
    size_t count = step == 0 ? (size_t)end + 1 : 0;
    for (int32_t i = at; step != 0 && i >= 0; i = first_of(units, i + step, end, units_of(target), step)) count++;
    size_t length = (size_t)end - count * (size_t)step;
    if (with->length != 0 && count > (INT32_MAX - length) / (size_t)with->length) out_of_memory();
    length += count * (size_t)with->length;
    if (length == 0) return kept(empty);
    struct array *result = new_string(length);
    uint16_t *out = (uint16_t *)result->elements;
    int32_t done = 0;
    for (; count != 0; count--) {
        memcpy(out, units + done, (size_t)(at - done) * sizeof *out);
        out += at - done;
        memcpy(out, with->elements, (size_t)with->length * sizeof *out);
        out += with->length;
        done = at + step;
        if (count != 1) at = step == 0 ? at + 1 : first_of(units, done, end, units_of(target), step);
    }
    memcpy(out, units + done, (size_t)(end - done) * sizeof *out);
    return result;
}

// The count is not negative.
struct array *zjar_string_repeat(struct array *string, int32_t count, struct array *empty) {
    if (count == 1) return kept(string);
    if (count == 0 || string->length == 0) return kept(empty);
    struct array *result = new_string((size_t)string->length * (size_t)count);
    size_t size = (size_t)string->length * sizeof(uint16_t);
    for (int32_t i = 0; i < count; i++) memcpy(result->elements + (size_t)i * size, string->elements, size);
    return result;
}

void zjar_string_copy(const struct array *string, int32_t begin, int32_t end, struct array *chars, int32_t at) {
    memcpy(chars->elements + (size_t)at * sizeof(uint16_t), units_of(string) + begin, (size_t)(end - begin) * sizeof(uint16_t));
}

// Fills an array of that length and returns it.
struct array *zjar_string_chars(const struct array *string, struct array *chars) {
    zjar_string_copy(string, 0, string->length, chars, 0);
    return kept(chars);
}

struct array *zjar_string_of_part(const struct array *chars, int32_t offset, int32_t count) {
    return string_from((const uint16_t *)chars->elements + offset, (size_t)count);
}

// Each byte is the low half of a character, and all have the same high one.
struct array *zjar_string_of_low_bytes(const struct array *bytes, int32_t high, int32_t offset, int32_t count) {
    struct array *string = new_string((size_t)count);
    for (int32_t i = 0; i < count; i++) {
        ((uint16_t *)string->elements)[i] = (uint16_t)((uint32_t)high << 8 | (uint8_t)bytes->elements[offset + i]);
    }
    return string;
}

// The first of these numbers that is no character, or -1.
int32_t zjar_no_character_at(const struct array *characters, int32_t offset, int32_t count) {
    for (int32_t i = offset; i < offset + count; i++) {
        if ((uint32_t)((const int32_t *)characters->elements)[i] > 0x10FFFF) return i;
    }
    return -1;
}

struct array *zjar_string_of_characters(const struct array *characters, int32_t offset, int32_t count) {
    struct text text = {0};
    for (int32_t i = offset; i < offset + count; i++) {
        uint16_t units[2];
        put(&text, units, (size_t)units_for(((const int32_t *)characters->elements)[i], units));
    }
    return string_of(&text);
}

bool zjar_joins_null(const struct array *delimiter, const struct array *strings) {
    for (int32_t i = 0; i < strings->length; i++) {
        if (((struct array **)strings->elements)[i] == NULL) return true;
    }
    return delimiter == NULL && strings->length > 1;
}

struct array *zjar_string_join(const struct array *delimiter, const struct array *strings) {
    struct text text = {0};
    for (int32_t i = 0; i < strings->length; i++) {
        if (i != 0) put_string(&text, delimiter);
        put_string(&text, ((struct array **)strings->elements)[i]);
    }
    return string_of(&text);
}

struct array *zjar_text_end(void) {
    struct array *string = new_string(written.length);
    if (written.length != 0) memcpy(string->elements, written.units, written.length * sizeof *written.units);
    written.length = 0;
    return string;
}

struct array *zjar_string_of_int(int32_t v) {
    zjar_text_int(v);
    return zjar_text_end();
}

struct array *zjar_string_of_long(int64_t v) {
    zjar_text_long(v);
    return zjar_text_end();
}

struct array *zjar_string_of_float(float v) {
    zjar_text_float(v);
    return zjar_text_end();
}

struct array *zjar_string_of_double(double v) {
    zjar_text_double(v);
    return zjar_text_end();
}

struct array *zjar_string_of_char(int32_t v) {
    zjar_text_char(v);
    return zjar_text_end();
}

// The characters that are digits in some radix up to 36: the first, how many,
// and the digit that the first one is. As in Java 17, which has Unicode 13.
static const struct { int32_t first, count, digit; } digits[] = {
{0x30, 10, 0}, {0x41, 26, 10}, {0x61, 26, 10}, {0x660, 10, 0}, {0x6F0, 10, 0}, {0x7C0, 10, 0},
    {0x966, 10, 0}, {0x9E6, 10, 0}, {0xA66, 10, 0}, {0xAE6, 10, 0}, {0xB66, 10, 0}, {0xBE6, 10, 0},
    {0xC66, 10, 0}, {0xCE6, 10, 0}, {0xD66, 10, 0}, {0xDE6, 10, 0}, {0xE50, 10, 0}, {0xED0, 10, 0},
    {0xF20, 10, 0}, {0x1040, 10, 0}, {0x1090, 10, 0}, {0x17E0, 10, 0}, {0x1810, 10, 0}, {0x1946, 10,
    0}, {0x19D0, 10, 0}, {0x1A80, 10, 0}, {0x1A90, 10, 0}, {0x1B50, 10, 0}, {0x1BB0, 10, 0}, {0x1C40,
    10, 0}, {0x1C50, 10, 0}, {0xA620, 10, 0}, {0xA8D0, 10, 0}, {0xA900, 10, 0}, {0xA9D0, 10, 0},
    {0xA9F0, 10, 0}, {0xAA50, 10, 0}, {0xABF0, 10, 0}, {0xFF10, 10, 0}, {0xFF21, 26, 10}, {0xFF41, 26,
    10}, {0x104A0, 10, 0}, {0x10D30, 10, 0}, {0x11066, 10, 0}, {0x110F0, 10, 0}, {0x11136, 10, 0},
    {0x111D0, 10, 0}, {0x112F0, 10, 0}, {0x11450, 10, 0}, {0x114D0, 10, 0}, {0x11650, 10, 0}, {0x116C0,
    10, 0}, {0x11730, 10, 0}, {0x118E0, 10, 0}, {0x11950, 10, 0}, {0x11C50, 10, 0}, {0x11D50, 10, 0},
    {0x11DA0, 10, 0}, {0x16A60, 10, 0}, {0x16B50, 10, 0}, {0x1D7CE, 10, 0}, {0x1D7D8, 10, 0}, {0x1D7E2,
    10, 0}, {0x1D7EC, 10, 0}, {0x1D7F6, 10, 0}, {0x1E140, 10, 0}, {0x1E2F0, 10, 0}, {0x1E950, 10, 0},
    {0x1FBF0, 10, 0},
};

int32_t zjar_digit(int32_t character, int32_t radix) {
    if (radix < 2 || radix > 36) return -1;
    for (size_t i = 0; i < sizeof digits / sizeof *digits && digits[i].first <= character; i++) {
        int32_t digit = character - digits[i].first;
        if (digit < digits[i].count) return digit + digits[i].digit < radix ? digit + digits[i].digit : -1;
    }
    return -1;
}

int32_t zjar_is_digit(int32_t character) {
    return zjar_digit(character, 10) >= 0;
}

int32_t zjar_for_digit(int32_t digit, int32_t radix) {
    if (radix < 2 || radix > 36 || digit < 0 || digit >= radix) return 0;
    return digit < 10 ? '0' + digit : 'a' + digit - 10;
}

int32_t zjar_is_space(int32_t character) {
    return character >= 0 && character <= 0xFFFF && is_space((uint16_t)character);
}

// Every box holds only its value.
void zjar_text_box(const struct object *box) {
    if (box == NULL) {
        put_text(&written, "null");
        return;
    }
    const void *value = box + 1;
    switch (box->type->name[strlen("java/lang/")]) {
        case 'B': // Byte or Boolean
            if (box->type->name[strlen("java/lang/B")] == 'y') zjar_text_int(*(const int8_t *)value);
            else zjar_text_boolean(*(const int8_t *)value);
            break;
        case 'S': zjar_text_int(*(const int16_t *)value); break;
        case 'I': zjar_text_int(*(const int32_t *)value); break;
        case 'L': zjar_text_long(*(const int64_t *)value); break;
        case 'F': zjar_text_float(*(const float *)value); break;
        case 'D': zjar_text_double(*(const double *)value); break;
        case 'C': zjar_text_char(*(const uint16_t *)value); break;
    }
}

void zjar_fill(struct array *boxes, const struct object *box_like, int32_t first) {
    const struct type *type = box_like->type;
    size_t size = type->size - sizeof(struct object);
    for (int32_t i = 0; i < boxes->length; i++) {
        int64_t value = first + i;
        struct object *box = zjar_new_object(type);
        memcpy(box + 1, &value, size < sizeof value ? size : sizeof value);
        ((struct object **)boxes->elements)[i] = box;
    }
}

// The value goes to `value` if the string is one.
static bool parse(const struct array *string, int32_t radix, int64_t *value) {
    if (string == NULL) return false;
    const uint16_t *units = units_of(string);
    bool negative = string->length != 0 && units[0] == '-';
    int32_t i = negative || (string->length != 0 && units[0] == '+');
    if (i == string->length) return false;
    // Below zero there is one more.
    int64_t result = 0;
    for (; i < string->length; i++) {
        int32_t digit = zjar_digit(units[i], radix);
        if (digit < 0 || __builtin_mul_overflow(result, radix, &result) || __builtin_sub_overflow(result, digit, &result)) return false;
    }
    if (!negative && result == INT64_MIN) return false;
    *value = negative ? result : -result;
    return true;
}

int32_t zjar_is_long(const struct array *string, int32_t radix) {
    int64_t value;
    return parse(string, radix, &value);
}

int32_t zjar_is_int(const struct array *string, int32_t radix) {
    int64_t value;
    return parse(string, radix, &value) && value == (int32_t)value;
}

int64_t zjar_parse_long(const struct array *string, int32_t radix) {
    int64_t value = 0;
    parse(string, radix, &value);
    return value;
}

int32_t zjar_parse_int(const struct array *string, int32_t radix) {
    return (int32_t)zjar_parse_long(string, radix);
}

struct array *zjar_unparsed(const struct array *string, int32_t radix) {
    struct text text = {0};
    if (string == NULL) {
        put_text(&text, "Cannot parse null string");
    } else if (radix < 2 || radix > 36) {
        put_text(&text, "radix ");
        put_long(&text, radix);
        put_text(&text, radix < 2 ? " less than Character.MIN_RADIX" : " greater than Character.MAX_RADIX");
    } else {
        put_text(&text, "For input string: \"");
        put_string(&text, string);
        put_text(&text, "\"");
        if (radix != 10) {
            put_text(&text, " under radix ");
            put_long(&text, radix);
        }
    }
    return string_of(&text);
}

struct array *zjar_outside(const struct array *string, int32_t radix) {
    struct text text = {0};
    put_text(&text, "Value out of range. Value:\"");
    put_string(&text, string);
    put_text(&text, "\" Radix:");
    put_long(&text, radix);
    return string_of(&text);
}

static struct array *in_radix(bool negative, uint64_t rest, int32_t radix) {
    char digit[66];
    size_t at = sizeof digit - 1;
    digit[at] = 0;
    if (radix < 2 || radix > 36) radix = 10;
    do digit[--at] = (char)zjar_for_digit((int32_t)(rest % (uint64_t)radix), radix);
    while ((rest /= (uint64_t)radix) != 0);
    if (negative) digit[--at] = '-';
    struct text text = {0};
    put_text(&text, digit + at);
    return string_of(&text);
}

struct array *zjar_in_radix(int64_t v, int32_t radix) {
    return in_radix(v < 0, v < 0 ? -(uint64_t)v : (uint64_t)v, radix);
}

struct array *zjar_unsigned_in_radix(int64_t v, int32_t radix) {
    return in_radix(false, (uint64_t)v, radix);
}

int32_t zjar_compare_unsigned(int64_t a, int64_t b) {
    return a == b ? 0 : (uint64_t)a < (uint64_t)b ? -1 : 1;
}

int64_t zjar_divide_unsigned(int64_t a, int64_t b) {
    return (int64_t)((uint64_t)a / (uint64_t)b);
}

int64_t zjar_remainder_unsigned(int64_t a, int64_t b) {
    return (int64_t)((uint64_t)a % (uint64_t)b);
}

// `clz` and `ctz` are not defined for 0.
#define BITS(name, type, unsigned_type, size, end) \
    int32_t zjar_bit_count_##name(type v) { return __builtin_popcount##end((unsigned_type)v); } \
    int32_t zjar_leading_zeros_##name(type v) { return v == 0 ? size : __builtin_clz##end((unsigned_type)v); } \
    int32_t zjar_trailing_zeros_##name(type v) { return v == 0 ? size : __builtin_ctz##end((unsigned_type)v); } \
    type zjar_highest_bit_##name(type v) { return v == 0 ? 0 : (type)((unsigned_type)1 << (size - 1 - __builtin_clz##end((unsigned_type)v))); } \
    type zjar_lowest_bit_##name(type v) { return (type)((unsigned_type)v & -(unsigned_type)v); } \
    type zjar_reverse_##name(type v) { return (type)__builtin_bitreverse##size((unsigned_type)v); } \
    type zjar_reverse_bytes_##name(type v) { return (type)__builtin_bswap##size((unsigned_type)v); } \
    type zjar_rotate_left_##name(type v, int32_t by) { return (type)((unsigned_type)v << (by & (size - 1)) | (unsigned_type)v >> (-(uint32_t)by & (size - 1))); } \
    type zjar_rotate_right_##name(type v, int32_t by) { return zjar_rotate_left_##name(v, -(by & (size - 1))); }
BITS(int, int32_t, uint32_t, 32, )
BITS(long, int64_t, uint64_t, 64, ll)

int32_t zjar_reverse_bytes_short(int32_t v) { return (int16_t)__builtin_bswap16((uint16_t)v); }

// Java has one NaN here, and orders all values: -0.0 is below 0.0, and NaN is
// above infinity.
#define FLOATING(name, integer, nan) \
    integer zjar_raw_##name##_bits(name v) { \
        integer number; \
        memcpy(&number, &v, sizeof number); \
        return number; \
    } \
    integer zjar_##name##_bits(name v) { return v != v ? nan : zjar_raw_##name##_bits(v); } \
    name zjar_##name##_of_bits(integer v) { \
        name number; \
        memcpy(&number, &v, sizeof number); \
        return number; \
    } \
    int32_t zjar_compare_##name(name a, name b) { \
        if (a < b) return -1; \
        if (a > b) return 1; \
        integer left = zjar_##name##_bits(a), right = zjar_##name##_bits(b); \
        return left == right ? 0 : left < right ? -1 : 1; \
    } \
    int32_t zjar_is_infinite_##name(name v) { return v == INFINITY || v == -INFINITY; } \
    int32_t zjar_is_finite_##name(name v) { return v - v == 0; } \
    name zjar_max_##name(name a, name b) { return zjar_compare_##name(a, b) >= 0 ? a : b; } \
    name zjar_min_##name(name a, name b) { return a != a ? a : b != b ? b : zjar_compare_##name(a, b) < 0 ? a : b; }
FLOATING(double, int64_t, 0x7FF8000000000000)
FLOATING(float, int32_t, 0x7FC00000)

static bool is_ascii_digit(uint16_t unit) {
    return unit >= '0' && unit <= '9';
}

static bool is_hex_digit(uint16_t unit) {
    return is_ascii_digit(unit) || ((unit | 0x20) >= 'a' && (unit | 0x20) <= 'f');
}

enum literal { is_decimal, is_empty, two_points, no_decimal };

// Whether the string is a FloatingPointLiteral as `Double.valueOf` describes
// it. `begin` and `end` get what is left without spaces at the ends. strtod
// takes more texts, and gives the same value for these.
static enum literal decimal_in(const struct array *string, int32_t *begin, int32_t *end) {
    const uint16_t *units = units_of(string);
    int32_t i = 0, last = string->length;
    while (i < last && units[i] <= ' ') i++;
    while (i < last && units[last - 1] <= ' ') last--;
    *begin = i;
    *end = last;
    if (i == last) return is_empty;
    if (units[i] == '+' || units[i] == '-') i++;
    static const char *const names[] = {"NaN", "Infinity"};
    for (int32_t n = 0; n < 2; n++) {
        int32_t length = (int32_t)strlen(names[n]), same = 0;
        if (last - i != length) continue;
        while (same < length && units[i + same] == (unsigned char)names[n][same]) same++;
        if (same == length) return is_decimal;
    }
    bool hex = last - i > 1 && units[i] == '0' && (units[i + 1] | 0x20) == 'x';
    if (hex) i += 2;
    int32_t count = 0, points = 0;
    for (; i < last && (units[i] == '.' || (hex ? is_hex_digit(units[i]) : is_ascii_digit(units[i]))); i++) {
        if (units[i] != '.') count++; else if (points++ != 0) return hex ? no_decimal : two_points;
    }
    if (count == 0) return no_decimal;
    if (i < last && (units[i] | 0x20) == (hex ? 'p' : 'e')) {
        i++;
        if (i < last && (units[i] == '+' || units[i] == '-')) i++;
        int32_t first = i;
        while (i < last && is_ascii_digit(units[i])) i++;
        if (i == first) return no_decimal;
    } else if (hex) {
        return no_decimal;
    }
    if (i < last && ((units[i] | 0x20) == 'f' || (units[i] | 0x20) == 'd')) i++;
    return i == last ? is_decimal : no_decimal;
}

int32_t zjar_is_decimal(const struct array *string) {
    int32_t begin, end;
    return decimal_in(string, &begin, &end) == is_decimal;
}

struct array *zjar_no_decimal(const struct array *string) {
    int32_t begin, end;
    struct text text = {0};
    enum literal which = decimal_in(string, &begin, &end);
    if (which == is_empty) {
        put_text(&text, "empty String");
    } else if (which == two_points) {
        put_text(&text, "multiple points");
    } else {
        put_text(&text, "For input string: \"");
        put(&text, units_of(string) + begin, (size_t)(end - begin));
        put_text(&text, "\"");
    }
    return string_of(&text);
}

// All of it is ASCII.
static char *decimal_text(const struct array *string) {
    int32_t begin, end;
    decimal_in(string, &begin, &end);
    char *text = malloc((size_t)(end - begin) + 1);
    if (text == NULL) out_of_memory();
    for (int32_t i = begin; i < end; i++) text[i - begin] = (char)units_of(string)[i];
    text[end - begin] = 0;
    return text;
}

double zjar_parse_double(const struct array *string) {
    char *text = decimal_text(string);
    double value = strtod(text, NULL);
    free(text);
    return value;
}

float zjar_parse_float(const struct array *string) {
    char *text = decimal_text(string);
    float value = strtof(text, NULL);
    free(text);
    return value;
}

int32_t zjar_parse_boolean(const struct array *string) {
    if (string == NULL || string->length != 4) return false;
    for (int32_t i = 0; i < 4; i++) if ((units_of(string)[i] | 0x20) != "true"[i]) return false;
    return true;
}

// The nearest integer, and the greater one if two are as near.
#define ROUND(name, type, down, least, most) \
    type zjar_round_##name(name v) { \
        name below = down(v); \
        if (v - below >= (name)0.5) below += 1; \
        return v != v ? 0 : below < (name)least ? least : below >= -(name)least ? most : (type)below; \
    }
ROUND(float, int32_t, floorf, INT32_MIN, INT32_MAX)
ROUND(double, int64_t, floor, INT64_MIN, INT64_MAX)

double zjar_random(void) {
    uint64_t bits;
    arc4random_buf(&bits, sizeof bits);
    return (double)(bits >> 11) * 0x1p-53;
}

double zjar_to_radians(double degrees) {
    return degrees * 0.017453292519943295;
}

double zjar_to_degrees(double radians) {
    return radians * 57.29577951308232;
}

int64_t zjar_multiply_high(int64_t a, int64_t b) {
    return (int64_t)((__int128)a * b >> 64);
}

// The divisor is not 0. The quotient by -1 can be too large.
int64_t zjar_floor_div(int64_t a, int64_t b) {
    if (b == -1) return (int64_t)-(uint64_t)a;
    return a / b - (a % b != 0 && (a < 0) != (b < 0));
}

int64_t zjar_floor_mod(int64_t a, int64_t b) {
    if (b == -1) return 0;
    int64_t rest = a % b;
    return rest != 0 && (rest < 0) != (b < 0) ? rest + b : rest;
}

#define PARTS(name, suffix, digits, bias) \
    int32_t zjar_exponent_##name(name v) { return (int32_t)(zjar_raw_##name##_bits(v) >> (digits - 1) & (2 * bias + 1)) - bias; } \
    name zjar_ulp_##name(name v) { \
        int32_t exponent = zjar_exponent_##name(v); \
        if (exponent > bias) return fabs##suffix(v); \
        return ldexp##suffix(1, (exponent < 1 - bias ? 1 - bias : exponent) - (digits - 1)); \
    } \
    name zjar_signum_##name(name v) { return v == 0 || v != v ? v : copysign##suffix(1, v); } \
    name zjar_sign_##name(name v) { return v != v ? 1 : v; } \
    name zjar_next_up_##name(name v) { return nextafter##suffix(v, INFINITY); } \
    name zjar_next_down_##name(name v) { return nextafter##suffix(v, -INFINITY); } \
    name zjar_next_after_##name(name v, double to) { \
        return v > to ? zjar_next_down_##name(v) : v < to ? zjar_next_up_##name(v) : v == to ? (name)to : (name)(v + to); \
    }
PARTS(double, , 53, 1023)
PARTS(float, f, 24, 127)

// `kind` is 0 for an index, 1 for a range from `a` to `b`, and 2 for one with
// `b` elements.
int32_t zjar_outside_range(int64_t a, int64_t b, int64_t length, int32_t kind) {
    if (kind == 0) return a < 0 || a >= length;
    if (kind == 1) return a < 0 || a > b || b > length;
    return (a | b | length) < 0 || b > length - a;
}

struct array *zjar_bounds_text(int64_t a, int64_t b, int64_t length, int32_t kind) {
    struct text text = {0};
    put_text(&text, kind == 0 ? "Index " : "Range [");
    put_long(&text, a);
    if (kind != 0) {
        put_text(&text, ", ");
        if (kind == 2) {
            put_long(&text, a);
            put_text(&text, " + ");
        }
        put_long(&text, b);
        put_text(&text, ")");
    }
    put_text(&text, " out of bounds for length ");
    put_long(&text, length);
    return string_of(&text);
}

int32_t zjar_is_range(int32_t start, int32_t end, int32_t length) {
    return start >= 0 && start <= end && end <= length;
}

struct array *zjar_range_text(int32_t start, int32_t end, int32_t length) {
    struct text text = {0};
    put_start(&text, start, end, length);
    return string_of(&text);
}

static uint16_t *units_in(const struct builder *builder) {
    return (uint16_t *)builder->units->elements;
}

static struct builder *same(struct builder *builder) {
    builder->object.count++;
    return builder;
}

// Units of another length, and what is in both.
static void move_units(struct builder *builder, int64_t length) {
    struct array *old = builder->units;
    builder->units = new_string((size_t)length);
    int32_t shorter = old->length < length ? old->length : (int32_t)length;
    memcpy(builder->units->elements, old->elements, (size_t)shorter * sizeof(uint16_t));
    zjar_free(&old->object);
}

// Grows as in Java, where `capacity` shows it.
static void make_room(struct builder *builder, int64_t least) {
    int64_t old = builder->units->length;
    if (least <= old) return;
    int64_t more = 2 * old + 2;
    move_units(builder, more < least || more > INT32_MAX ? least : more);
}

void zjar_builder_open(struct builder *builder, int32_t length, int32_t more) {
    builder->units = new_string((size_t)length + (size_t)more);
}

void zjar_builder_ensure(struct builder *builder, int32_t least) {
    make_room(builder, least);
}

void zjar_builder_trim(struct builder *builder) {
    if (builder->count < builder->units->length) move_units(builder, builder->count);
}

void zjar_builder_resize(struct builder *builder, int32_t length) {
    make_room(builder, length);
    if (length > builder->count) memset(units_in(builder) + builder->count, 0, (size_t)(length - builder->count) * sizeof(uint16_t));
    builder->count = length;
}

// Leaves `length` units, whatever they are, where those from `start` to `end`
// were.
static uint16_t *open_gap(struct builder *builder, int32_t start, int32_t end, int32_t length) {
    int64_t count = (int64_t)builder->count - (end - start) + length;
    make_room(builder, count);
    uint16_t *units = units_in(builder);
    memmove(units + start + length, units + end, (size_t)(builder->count - end) * sizeof *units);
    builder->count = (int32_t)count;
    return units + start;
}

static struct builder *splice(struct builder *builder, int32_t start, int32_t end, const uint16_t *units, int32_t length) {
    uint16_t *gap = open_gap(builder, start, end, length);
    memcpy(gap, units, (size_t)length * sizeof *units);
    return same(builder);
}

struct builder *zjar_builder_splice(struct builder *builder, int32_t start, int32_t end, const struct array *string) {
    static const uint16_t null[] = {'n', 'u', 'l', 'l'};
    return string == NULL ? splice(builder, start, end, null, 4) : splice(builder, start, end, units_of(string), string->length);
}

// Of a string or an array of char.
struct builder *zjar_builder_insert(struct builder *builder, int32_t at, const struct array *from, int32_t start, int32_t end) {
    return splice(builder, at, at, units_of(from) + start, end - start);
}

struct builder *zjar_builder_insert_builder(struct builder *builder, int32_t at, const struct builder *from, int32_t start, int32_t end) {
    uint16_t *gap = open_gap(builder, at, at, end - start);
    // One at a time, because it can be the same builder. Java reads it after
    // the gap is there too.
    for (int32_t i = start; i < end; i++) gap[i - start] = units_in(from)[i];
    return same(builder);
}

static struct builder *append(struct builder *builder, const uint16_t *units, size_t length) {
    if (length > INT32_MAX) out_of_memory();
    return splice(builder, builder->count, builder->count, units, (int32_t)length);
}

struct builder *zjar_builder_append_string(struct builder *builder, const struct array *string) {
    return zjar_builder_splice(builder, builder->count, builder->count, string);
}

struct builder *zjar_builder_append_char(struct builder *builder, int32_t v) {
    make_room(builder, (int64_t)builder->count + 1);
    units_in(builder)[builder->count++] = (uint16_t)v;
    return same(builder);
}

struct builder *zjar_builder_append_character(struct builder *builder, int32_t character) {
    uint16_t units[2];
    return append(builder, units, (size_t)units_for(character, units));
}

int32_t zjar_is_character(int32_t character) {
    return character >= 0 && character <= 0x10FFFF;
}

struct array *zjar_no_character(int32_t character) {
    char digits[64];
    snprintf(digits, sizeof digits, "Not a valid Unicode code point: 0x%X", (unsigned)character);
    struct text text = {0};
    put_text(&text, digits);
    return string_of(&text);
}

static struct builder *append_written(struct builder *builder) {
    size_t length = written.length;
    written.length = 0;
    return append(builder, written.units, length);
}

struct builder *zjar_builder_append_boolean(struct builder *builder, int32_t v) {
    zjar_text_boolean(v);
    return append_written(builder);
}

struct builder *zjar_builder_append_int(struct builder *builder, int32_t v) {
    zjar_text_int(v);
    return append_written(builder);
}

struct builder *zjar_builder_append_long(struct builder *builder, int64_t v) {
    zjar_text_long(v);
    return append_written(builder);
}

struct builder *zjar_builder_append_float(struct builder *builder, float v) {
    zjar_text_float(v);
    return append_written(builder);
}

struct builder *zjar_builder_append_double(struct builder *builder, double v) {
    zjar_text_double(v);
    return append_written(builder);
}

struct array *zjar_string_of_builder(const struct builder *builder) {
    return string_from(units_in(builder), (size_t)builder->count);
}

struct array *zjar_builder_cut(const struct builder *builder, int32_t start, int32_t end, struct array *empty) {
    return start == end ? kept(empty) : string_from(units_in(builder) + start, (size_t)(end - start));
}

void zjar_builder_copy(const struct builder *builder, int32_t start, int32_t end, struct array *chars, int32_t at) {
    zjar_string_copy(builder->units, start, end, chars, at);
}

int32_t zjar_builder_compare(const struct builder *builder, const struct builder *other) {
    return compared(units_in(builder), builder->count, units_in(other), other->count);
}

int32_t zjar_builder_index(const struct builder *builder, const struct array *string, int32_t from) {
    return index_in(units_in(builder), builder->count, string, from);
}

int32_t zjar_builder_last_index(const struct builder *builder, const struct array *string, int32_t from) {
    return last_index_in(units_in(builder), builder->count, string, from);
}

// A pair of surrogates stays in its order.
struct builder *zjar_builder_reverse(struct builder *builder) {
    uint16_t *units = units_in(builder);
    for (int32_t i = 0, j = builder->count - 1; i < j; i++, j--) {
        uint16_t unit = units[i];
        units[i] = units[j];
        units[j] = unit;
    }
    for (int32_t i = 0; i + 1 < builder->count; i++) {
        if ((units[i] & 0xFC00) != 0xDC00 || (units[i + 1] & 0xFC00) != 0xD800) continue;
        uint16_t low = units[i];
        units[i] = units[i + 1];
        units[++i] = low;
    }
    return same(builder);
}

// As `Throwable.toString`, for the result of `getLocalizedMessage`.
struct array *zjar_throwable_text(const struct throwable *exception, const struct array *message) {
    struct text text = {0};
    put_name(&text, exception->object.type->name);
    if (message != NULL) {
        put_text(&text, ": ");
        put_string(&text, message);
    }
    return string_of(&text);
}

// The message of `initCause` for an exception that has a cause.
struct array *zjar_overwrite(const struct array *cause) {
    struct text text = {0};
    put_text(&text, "Can't overwrite cause with ");
    if (cause == NULL) put_text(&text, "null"); else put_string(&text, cause);
    return string_of(&text);
}

int32_t zjar_suppressed_count(const struct throwable *exception) {
    int32_t count = 0;
    for (const struct suppressed *link = exception->first; link != NULL; link = link->next) count++;
    return count;
}

// Fills an array of that length and returns it.
struct array *zjar_suppressed(struct array *all, const struct throwable *exception) {
    struct throwable **element = (struct throwable **)all->elements;
    for (const struct suppressed *link = exception->first; link != NULL; link = link->next) {
        link->exception->object.count++;
        *element++ = link->exception;
    }
    all->object.count++;
    return all;
}

static struct array *index_message(const char *start, int64_t index) {
    struct text text = {0};
    put_text(&text, start);
    put_long(&text, index);
    return string_of(&text);
}

struct array *zjar_index_message(int32_t index) {
    return index_message("Index out of range: ", index);
}

struct array *zjar_long_index_message(int64_t index) {
    return index_message("Index out of range: ", index);
}

struct array *zjar_array_index_message(int32_t index) {
    return index_message("Array index out of range: ", index);
}

struct array *zjar_string_index_message(int32_t index) {
    return index_message("String index out of range: ", index);
}

// The initializer of a class, or of one that it needs first, threw this. The
// class can never be used after that, and `*failure` keeps what to say then. An
// exception becomes the cause of an ExceptionInInitializerError, but a
// java.lang.Error goes on as it is (JVMS 5.5). What a superclass has failed
// with is always one.
struct throwable *zjar_failed(struct throwable *exception, struct failure **known) {
    struct failure *failure = calloc(1, sizeof *failure);
    if (failure == NULL) out_of_memory();
    put_text(&failure->text, "Exception ");
    if (exception->computed) put_name(&failure->text, exception->object.type->name);
    else put_exception(&failure->text, exception);
    put_text(&failure->text, " [in thread \"");
#ifdef ZJAR_THREADS
    if (current->name != NULL) put_string(&failure->text, current->name); else
#endif
    put_text(&failure->text, "main");
    put_text(&failure->text, "\"]");
    retain((struct object *)(failure->trace = exception->trace));
    retain((struct object *)(failure->elements = exception->elements));
    failure->next = failures;
    *known = failures = failure;
    if (is_a(&exception->object, "java/lang/Error")) return exception;
    struct throwable *wrapper = made(initializer, NULL);
    wrapper->cause = exception;
    return wrapper;
}

struct throwable *zjar_throw_no_class(const char *name, const struct failure *failure) {
    struct text text = {0}, why = {0};
    put_text(&text, "Could not initialize class ");
    put_name(&text, name);
    put(&why, failure->text.units, failure->text.length);
    struct throwable *exception = made(no_class, &text), *cause = made(initializer, &why);
    drop(&cause->trace->object);
    retain((struct object *)(cause->trace = failure->trace));
    retain((struct object *)(cause->elements = failure->elements));
    exception->cause = cause;
    exception->has_cause = true;
    return exception;
}

// Prints what `java -jar` does, but of the methods only those of the program.
__attribute__((noreturn)) void zjar_uncaught(const struct throwable *exception) {
    struct text text = {0};
    const struct array *above = NULL;
    put_text(&text, "Exception in thread \"main\" ");
    if (zjar_initializing != 0 && !is_a(&exception->object, "java/lang/Error")) {
        put_text(&text, "java.lang.ExceptionInInitializerError");
        above = trace_for(exception, true);
        put_trace(&text, above, NULL);
        put_text(&text, "\nCaused by: ");
    }
    put_exception(&text, exception);
    put_trace(&text, exception->trace, above);
    for (; exception->cause != NULL; exception = exception->cause) {
        put_text(&text, "\nCaused by: ");
        put_exception(&text, exception->cause);
        put_trace(&text, exception->cause->trace, exception->trace);
    }
    put_text(&text, "\n");
    print(true, text.units, text.length);
    exit(1);
}

// After that report, which ended with this exception if it is not null.
__attribute__((noreturn)) void zjar_reported(const struct throwable *exception) {
    if (exception != NULL) {
        struct text text = {0};
        put_text(&text, "\nException: ");
        put_name(&text, exception->object.type->name);
        put_text(&text, " thrown from the UncaughtExceptionHandler in thread \"main\"\n");
        print(true, text.units, text.length);
    }
    exit(1);
}

// Reads one character of UTF-8 and moves `*at` past it. What is not UTF-8
// gives U+FFFD, as often as in Java: for a surrogate and for a character that
// the text ends in once, else once for each byte that cannot go on.
// `*cut` tells that it is the end which is missing.
static uint32_t next_character(const unsigned char **at, const unsigned char *end, bool *cut) {
    const unsigned char *in = *at;
    uint32_t first = in[0];
    *at += 1;
    if (first < 0x80) return first;
    if (first < 0xC2 || first > 0xF4) return 0xFFFD;
    int more = first < 0xE0 ? 1 : first < 0xF0 ? 2 : 3;
    uint32_t character = first & (0x3F >> more);
    for (int i = 1; i <= more; i++) {
        // The second byte is where a longer form than needed, and what is above
        // U+10FFFF, show.
        bool goes_on = in + i < end && (in[i] & 0xC0) == 0x80 && !(i == 1 && ((first == 0xE0 && in[i] < 0xA0) ||
                       (first == 0xF0 && in[i] < 0x90) || (first == 0xF4 && in[i] >= 0x90)));
        *cut = in + i >= end;
        if (!goes_on) return 0xFFFD;
        character = character << 6 | (in[i] & 0x3F);
        *at += 1;
    }
    return character >= 0xD800 && character < 0xE000 ? 0xFFFD : character;
}

// As `charsets` in library.zig.
enum charset { us_ascii, iso_8859_1, utf_8, utf_16be, utf_16le, utf_16 };

// A half of a surrogate pair without the other half gives U+FFFD, and so does
// what the text ends in. In Java the first half takes what follows it along.
static uint32_t next_of_pairs(const unsigned char **at, const unsigned char *end, bool little, bool *cut) {
    const unsigned char *in = *at;
    uint32_t units[2] = {0, 0};
    for (int i = 0; i < 2; i++) {
        *at = end;
        *cut = end - in < 2 * i + 2;
        if (*cut) return 0xFFFD;
        units[i] = little ? in[2 * i] | (uint32_t)in[2 * i + 1] << 8 : (uint32_t)in[2 * i] << 8 | in[2 * i + 1];
        *at = in + 2 * i + 2;
        if (i == 0 && (units[0] & 0xFC00) != 0xD800) return (units[0] & 0xFC00) == 0xDC00 ? 0xFFFD : units[0];
    }
    return (units[1] & 0xFC00) == 0xDC00 ? 0x10000 + ((units[0] & 0x3FF) << 10 | (units[1] & 0x3FF)) : 0xFFFD;
}

static uint32_t next_of(const unsigned char **at, const unsigned char *end, enum charset charset, bool *cut) {
    *cut = false;
    if (charset == utf_8) return next_character(at, end, cut);
    if (charset > utf_8) return next_of_pairs(at, end, charset == utf_16le, cut);
    uint32_t byte = *(*at)++;
    return charset == us_ascii && byte > 0x7F ? 0xFFFD : byte;
}

// The mark for the order of the bytes is part of the text for the other charsets.
static enum charset after_mark(const unsigned char **text, const unsigned char *end, enum charset charset) {
    if (charset != utf_16 || end - *text < 2) return charset;
    const unsigned char *mark = *text;
    bool little = mark[0] == 0xFF && mark[1] == 0xFE;
    if (little || (mark[0] == 0xFE && mark[1] == 0xFF)) *text += 2;
    return little ? utf_16le : utf_16be;
}

static uint16_t *put_units(uint16_t *units, uint32_t character) {
    if (character > 0xFFFF) {
        *units++ = (uint16_t)(0xD7C0 + (character >> 10));
        character = 0xDC00 | (character & 0x3FF);
    }
    *units++ = (uint16_t)character;
    return units;
}

static struct array *decode(const unsigned char *text, const unsigned char *end, enum charset charset) {
    bool cut;
    charset = after_mark(&text, end, charset);
    size_t length = 0;
    for (const unsigned char *at = text; at < end;) length += next_of(&at, end, charset, &cut) > 0xFFFF ? 2 : 1;
    struct array *string = new_string(length);
    uint16_t *units = (uint16_t *)string->elements;
    for (const unsigned char *at = text; at < end;) units = put_units(units, next_of(&at, end, charset, &cut));
    return string;
}

static bool is_replacement(const unsigned char *text, const unsigned char *end, enum charset charset) {
    if (charset == utf_8) return end - text == 3 && text[0] == 0xEF && text[1] == 0xBF && text[2] == 0xBD;
    return charset > utf_8 && end - text == 2 && (charset == utf_16le ? text[1] == 0xFF && text[0] == 0xFD : text[0] == 0xFF && text[1] == 0xFD);
}

// Decodes from a part of the bytes to a part of the characters, as much as fits.
// A character whose end is missing stays, unless these are the last bytes. The
// result has the number of characters in the low half, with the highest bit set
// if no room was left for a pair, then 16 bits with the number of bytes, and the
// charset, which the mark for the order of the bytes changes. What to do with
// bytes that are no text is above the charset: 0 to replace them, 1 to stop and
// 2 to leave them out. Where it stopped, their number is above the charset too.
// The highest 16 bits say what differs between U+FFFD and what replaces them.
int64_t zjar_decode_some(const struct array *bytes, int32_t from, int32_t to, struct array *characters, int32_t at, int32_t end, int32_t how, int32_t last) {
    const unsigned char *start = (const unsigned char *)bytes->elements;
    const unsigned char *text = start + from;
    uint16_t *units = (uint16_t *)characters->elements + at;
    int32_t room = end - at;
    bool full = false;
    enum charset now = after_mark(&text, start + to, (enum charset)(how & 0xFF));
    int action = how >> 8 & 3;
    const uint32_t other = (uint32_t)how >> 16;
    int64_t wrong = 0;
    while (text < start + to && (room > 0 || action == 1) && !full) {
        bool cut;
        const unsigned char *next = text;
        uint32_t character = next_of(&next, start + to, now, &cut);
        if (cut && !last) break;
        // U+FFFD can be in the text.
        bool is_wrong = (action != 0 || other != 0) && character == 0xFFFD && !is_replacement(text, next, now);
        // Java finds these even if there is no room.
        bool seen = now > utf_8 || (now == utf_8 && next - text == 1 && (*text < 0xC2 || *text > 0xDF)) || (now == utf_8 && next - text == 2 && *text >= 0xF0);
        if (room == 0 && !(is_wrong && seen && !cut)) break;
        // Java looks at the last byte of four only if there is room for a pair.
        full = room < 2 && (character > 0xFFFF || (now == utf_8 && *text >= 0xF0 && next - text == 3 && !cut));
        if (full) break;
        if (is_wrong && action == 1) {
            wrong = next - text;
            break;
        }
        if (is_wrong && action == 2) {
            text = next;
            continue;
        }
        if (is_wrong) character ^= other;
        units = put_units(units, character);
        room -= character > 0xFFFF ? 2 : 1;
        text = next;
    }
    uint32_t count = (uint32_t)(end - at - room) | (uint32_t)full << 31;
    return wrong << 56 | (int64_t)now << 48 | (text - start - from) << 32 | count;
}

struct array *zjar_decode(const struct array *bytes, int32_t offset, int32_t count, int32_t charset) {
    const unsigned char *text = (const unsigned char *)bytes->elements + offset;
    return decode(text, text + count, (enum charset)charset);
}

// Puts the bytes of a character, and counts them. A half of a surrogate pair
// gives what stands for a character that the charset does not have.
static int encode_character(unsigned char put[4], uint32_t character, enum charset charset) {
    if ((character & 0xFFFFF800) == 0xD800) character = charset > utf_8 ? 0xFFFD : '?';
    if (charset == utf_8) return put_utf_8(put, character);
    if (charset < utf_8) {
        put[0] = (unsigned char)(character > (charset == us_ascii ? 0x7F : 0xFF) ? '?' : character);
        return 1;
    }
    uint32_t both = character > 0xFFFF ? (0xD7C0 + (character >> 10)) << 16 | 0xDC00 | (character & 0x3FF) : character;
    int count = character > 0xFFFF ? 4 : 2;
    for (int at = 0; at < count; at++) put[at ^ (charset == utf_16le)] = (unsigned char)(both >> 8 * (count - 1 - at));
    return count;
}

static uint32_t pair_of(uint32_t first, uint32_t second) {
    return 0x10000 + ((first & 0x3FF) << 10 | (second & 0x3FF));
}

// Counts the bytes, and puts them if there is a place for them.
static int64_t encode(const struct array *string, enum charset charset, unsigned char *bytes) {
    const uint16_t *units = units_of(string);
    int64_t size = 0;
    if (charset == utf_16 && string->length > 0) {
        if (bytes != NULL) memcpy(bytes, "\xFE\xFF", 2);
        size = 2;
    }
    for (int32_t i = 0; i < string->length; i++) {
        uint32_t character = units[i];
        unsigned char put[4];
        if ((character & 0xFC00) == 0xD800 && i + 1 < string->length && (units[i + 1] & 0xFC00) == 0xDC00) character = pair_of(character, units[++i]);
        int count = encode_character(put, character, charset);
        if (bytes != NULL) memcpy(bytes + size, put, (size_t)count);
        size += count;
    }
    return size;
}

// Encodes from a part of the characters to a part of the bytes, as much as fits.
// `half` is 0 or the first half of a surrogate pair before them. Such a half at
// the end stays, unless these are the last characters. The result has 16 bits
// each with the number of characters, where the bytes end, the half that stays,
// and the charset, which is another after the mark for the order of the bytes.
//
// If a write fails, Java has the half before the characters again, or the last
// of those that follow it, until what comes after that is encoded too. Such a
// half that is encoded already has the bit `encoded` here.
//
// Above the charset are two bits each for what to do with a half without the
// other one, and with a character that the charset does not have: 0 puts what
// stands for one, 1 stops and 2 leaves it out. Where it stops, the next two bits
// of the result are 1 for such a half, or one more than the number of characters.
int64_t zjar_encode_some(const struct array *characters, int32_t from, int32_t to, struct array *bytes, int32_t at, int32_t end, int32_t charset, int32_t half, int32_t last) {
    enum { encoded = 0x400 };
    const uint16_t *units = characters == NULL ? NULL : units_of(characters);
    unsigned char *out = (unsigned char *)bytes->elements;
    int32_t next = from;
    enum charset now = (enum charset)(charset & 0xFF);
    const int32_t actions = charset & 0xF00;
    int64_t problem = 0;
    bool waits = half != 0 && (half & encoded) == 0;
    while (next < to || (last && waits)) {
        // Java looks for room first with this charset only.
        if (now == iso_8859_1 && at == end) break;
        // As in Java, before a half of a pair that stays.
        if (now == utf_16) {
            if (end - at < 2) break;
            memcpy(out + at, "\xFE\xFF", 2);
            at += 2;
            now = utf_16be;
        }
        uint32_t character = waits ? (uint32_t)half : units[next];
        int32_t after = next + !waits;
        bool alone = false;
        const int32_t before = half;
        if ((character & 0xFC00) == 0xD800) {
            if (after == to && !last) {
                half = (int32_t)character;
                waits = true;
                next = after;
                break;
            }
            if (half != 0) half = (int32_t)character | (waits ? 0 : encoded);
            alone = after == to || (units[after] & 0xFC00) != 0xDC00;
            if (!alone) character = pair_of(character, units[after++]);
        }
        unsigned char put[4];
        int count = encode_character(put, character, now);
        if (actions != 0) {
            bool lone = (character & 0xFFFFF800) == 0xD800, unknown = !lone && now < utf_8 && character > (now == us_ascii ? 0x7F : 0xFF);
            int32_t action = lone ? actions >> 8 & 3 : unknown ? actions >> 10 : 0;
            if (action == 1) {
                half = before;
                problem = lone ? 1 : character > 0xFFFF ? 3 : 2;
                break;
            }
            if (action == 2) count = 0;
        }
        if (count > end - at) break;
        memcpy(out + at, put, (size_t)count);
        at += count;
        next = after;
        waits = false;
        half = alone && half != 0 ? half | encoded : 0;
    }
    if (!waits && next == to) half = 0;
    return problem << 60 | (int64_t)(now | actions) << 48 | (int64_t)half << 32 | (int64_t)at << 16 | (next - from);
}

// Negative, so that no array is made, if no array can have that many.
int32_t zjar_encoded_size(const struct array *string, int32_t charset) {
    int64_t size = encode(string, (enum charset)charset, NULL);
    return size > INT32_MAX ? -1 : (int32_t)size;
}

struct array *zjar_encode(const struct array *string, struct array *bytes, int32_t charset) {
    encode(string, (enum charset)charset, (unsigned char *)bytes->elements);
    return kept(bytes);
}

static int argument_count;
static char **arguments;

// The argument of `main`: what follows the name of the program.
struct array *zjar_arguments(const struct type *array_type) {
    int count = argument_count > 1 ? argument_count - 1 : 0;
    struct array *all = zjar_new_array(array_type, count);
    for (int i = 0; i < count; i++) {
        const unsigned char *text = (const unsigned char *)arguments[i + 1];
        ((struct array **)all->elements)[i] = decode(text, text + strlen(arguments[i + 1]), utf_8);
    }
    return all;
}

// What `java.util.Arrays` and `System.arraycopy` do without calling a method of
// an element. The second letter of the name of an array's type tells what its
// elements are.
static char elements_of(const struct array *array) {
    return array->object.type->name[1];
}

static bool holds_references(const struct array *array) {
    return array->object.type->holds != NULL;
}

int32_t zjar_array_kind(const struct array *object) {
    if (object == NULL || object->object.type->name[0] != '[') return 0;
    return holds_references(object) ? 2 : 1;
}

// The first of these elements that the other array cannot hold, or `count`. The
// arrays have the same type or both hold references.
static int32_t first_misfit(const struct array *from, int32_t at, const struct array *to, int32_t count) {
    const struct type *type = to->object.type;
    if (from->object.type == type) return count;
    for (int32_t i = 0; i < count; i++) {
        const struct object *element = ((struct object *const *)from->elements)[at + i];
        if (element == NULL) continue;
        int64_t number = element->type->number;
        if ((type->holds[number / 8] >> number % 8 & 1) == 0) return i;
    }
    return count;
}

bool zjar_cannot_copy(const struct array *from, int32_t at, const struct array *to, int32_t put, int32_t count) {
    return zjar_array_kind(from) == 0 || zjar_array_kind(to) == 0 || at < 0 || put < 0 || count < 0 ||
        (int64_t)at + count > from->length || (int64_t)put + count > to->length ||
        (from->object.type != to->object.type && (!holds_references(from) || !holds_references(to))) ||
        first_misfit(from, at, to, count) != count;
}

// The arrays can be the same.
void zjar_array_copy(const struct array *from, int32_t at, struct array *to, int32_t put, int32_t count) {
    size_t size = from->object.type->size;
    if (holds_references(from)) {
        struct object **read = (struct object **)from->elements + at;
        struct object **write = (struct object **)to->elements + put;
#ifdef ZJAR_CIRCLES
        if (from != to) no_circle(&to->object, read, count);
#endif
        for (int32_t i = 0; i < count; i++) retain(read[i]);
        for (int32_t i = 0; i < count; i++) {
            if (write[i] != NULL && --write[i]->count == 0) zjar_free(write[i]);
        }
    }
    memmove(to->elements + (size_t)put * size, from->elements + (size_t)at * size, (size_t)count * size);
}

static const char *word_of(char kind) {
    switch (kind) {
        case 'Z': return "boolean";
        case 'B': return "byte";
        case 'C': return "char";
        case 'S': return "short";
        case 'I': return "int";
        case 'J': return "long";
        case 'F': return "float";
        case 'D': return "double";
        default: return "object array";
    }
}

static struct throwable *no_copy(const char *what, int64_t index, const struct array *array) {
    struct text text = {0};
    put_text(&text, "arraycopy: ");
    put_text(&text, what);
    put_long(&text, index);
    put_text(&text, " out of bounds for ");
    put_text(&text, word_of(elements_of(array)));
    put_text(&text, "[");
    put_long(&text, array->length);
    put_text(&text, "]");
    return made(array_index, &text);
}

static struct throwable *negative_copy(int32_t count) {
    struct text text = {0};
    put_text(&text, "arraycopy: length ");
    put_long(&text, count);
    put_text(&text, " is negative");
    return made(array_index, &text);
}

static struct throwable *not_an_array(const char *which, const struct array *object) {
    struct text text = {0};
    put_text(&text, "arraycopy: ");
    put_text(&text, which);
    put_text(&text, " type ");
    put_name(&text, object->object.type->name);
    put_text(&text, " is not an array");
    return made(array_store, &text);
}

// As HotSpot names the type of the elements, which are references.
static void put_element_type(struct text *text, const struct array *array) {
    const char *name = array->object.type->name + 1;
    put_name(text, name[0] == 'L' ? name + 1 : name);
    if (name[0] == 'L') text->length--;
}

extern const int64_t zjar_type_count;

// Whether the first one can hold each object of the program that the other can.
static bool holds_all_of(const struct array *array, const struct array *other) {
    for (int64_t i = 0; i < (zjar_type_count + 7) / 8; i++) {
        if (other->object.type->holds[i] & ~array->object.type->holds[i]) return false;
    }
    return true;
}

// Copies what comes before the first element that does not fit, as Java does.
struct throwable *zjar_throw_copy(const struct array *from, int32_t at, struct array *to, int32_t put, int32_t count) {
    if (from == NULL || to == NULL) return made(null_pointer, NULL);
    if (zjar_array_kind(from) == 0) return not_an_array("source", from);
    if (zjar_array_kind(to) == 0) return not_an_array("destination", to);
    struct text text = {0};
    if (from->object.type != to->object.type && (!holds_references(from) || !holds_references(to))) {
        put_text(&text, "arraycopy: type mismatch: can not copy ");
        put_text(&text, word_of(elements_of(from)));
        put_text(&text, "[] into ");
        put_text(&text, word_of(elements_of(to)));
        put_text(&text, "[]");
        return made(array_store, &text);
    }
    if (at < 0) return no_copy("source index ", at, from);
    if (put < 0) return no_copy("destination index ", put, to);
    if (count < 0) return negative_copy(count);
    if ((int64_t)at + count > from->length) return no_copy("last source index ", (int64_t)at + count, from);
    if ((int64_t)put + count > to->length) return no_copy("last destination index ", (int64_t)put + count, to);
    zjar_array_copy(from, at, to, put, first_misfit(from, at, to, count));
    bool narrower = holds_all_of(from, to);
    put_text(&text, narrower ? "arraycopy: element type mismatch: can not cast one of the elements of " : "arraycopy: type mismatch: can not copy ");
    put_element_type(&text, from);
    put_text(&text, narrower ? "[] to the type of the destination array, " : "[] into ");
    put_element_type(&text, to);
    if (!narrower) put_text(&text, "[]");
    return made(array_store, &text);
}

struct throwable *zjar_throw_slice(int32_t from, int32_t to, int32_t length) {
    (void)length;
    struct text text = {0};
    put_text(&text, "Array index out of range: ");
    put_long(&text, from < 0 ? from : to);
    return made(array_index, &text);
}

bool zjar_has_no_start(const struct array *array, int32_t from, int32_t to) {
    (void)to;
    return from < 0 || from > array->length;
}

struct throwable *zjar_throw_copy_start(const struct array *array, int32_t from, int32_t to) {
    (void)to;
    return from < 0 ? no_copy("source index ", from, array) : negative_copy(array->length - from);
}

// A new array with these elements, and zeros after the last one.
struct array *zjar_copy_range(const struct array *array, int32_t from, int32_t to) {
    int32_t length = (int32_t)((uint32_t)to - (uint32_t)from);
    struct array *copy = zjar_new_array(array->object.type, length);
    int32_t there = array->length - from;
    size_t size = array->object.type->size;
    memcpy(copy->elements, array->elements + (size_t)from * size, (size_t)(there < length ? there : length) * size);
    each_reference(&copy->object, retain);
    return copy;
}

// An element that fits in an `int`.
static int32_t int_at(const struct array *array, int32_t index) {
    const char *elements = array->elements;
    switch (elements_of(array)) {
        case 'I': return ((const int32_t *)elements)[index];
        case 'S': return ((const int16_t *)elements)[index];
        case 'C': return ((const uint16_t *)elements)[index];
        default: return ((const int8_t *)elements)[index];
    }
}

static int64_t long_at(const struct array *array, int32_t index) {
    return ((const int64_t *)array->elements)[index];
}

static float float_at(const struct array *array, int32_t index) {
    return ((const float *)array->elements)[index];
}

static double double_at(const struct array *array, int32_t index) {
    return ((const double *)array->elements)[index];
}

struct array *zjar_array_text(const struct array *array) {
    if (array == NULL) {
        put_text(&written, "null");
        return zjar_text_end();
    }
    put_text(&written, "[");
    for (int32_t i = 0; i < array->length; i++) {
        if (i != 0) put_text(&written, ", ");
        switch (elements_of(array)) {
            case 'Z': zjar_text_boolean(int_at(array, i)); break;
            case 'C': zjar_text_char(int_at(array, i)); break;
            case 'J': zjar_text_long(long_at(array, i)); break;
            case 'F': zjar_text_float(float_at(array, i)); break;
            case 'D': zjar_text_double(double_at(array, i)); break;
            default: zjar_text_int(int_at(array, i));
        }
    }
    put_text(&written, "]");
    return zjar_text_end();
}

// As `floatToIntBits` and `doubleToLongBits`, which know only one NaN.
static int32_t bits_of_float(float v) {
    int32_t bits;
    memcpy(&bits, &v, sizeof bits);
    return v != v ? 0x7fc00000 : bits;
}

static int64_t bits_of_double(double v) {
    int64_t bits;
    memcpy(&bits, &v, sizeof bits);
    return v != v ? INT64_C(0x7ff8000000000000) : bits;
}

int32_t zjar_array_hash(const struct array *array) {
    if (array == NULL) return 0;
    uint32_t hash = 1;
    for (int32_t i = 0; i < array->length; i++) {
        uint64_t bits;
        switch (elements_of(array)) {
            case 'Z': bits = int_at(array, i) != 0 ? 1231 : 1237; break;
            case 'F': bits = (uint32_t)bits_of_float(float_at(array, i)); break;
            case 'J': bits = (uint64_t)long_at(array, i); bits ^= bits >> 32; break;
            case 'D': bits = (uint64_t)bits_of_double(double_at(array, i)); bits ^= bits >> 32; break;
            default: bits = (uint64_t)int_at(array, i);
        }
        hash = 31 * hash + (uint32_t)bits;
    }
    return (int32_t)hash;
}

static int32_t order(int64_t one, int64_t other) {
    return (one > other) - (one < other);
}

// As `Double.compare`: -0.0 is below 0.0, and NaN is above all others.
static int32_t compare_doubles(double one, double other) {
    if (one < other) return -1;
    if (one > other) return 1;
    return order(bits_of_double(one), bits_of_double(other));
}

// As the static `compare` or `compareUnsigned` of the wrapper class.
static int32_t compare_elements(const struct array *one, int32_t at, const struct array *other, int32_t other_at, bool is_unsigned) {
    switch (elements_of(one)) {
        case 'J': {
            uint64_t flip = is_unsigned ? UINT64_C(1) << 63 : 0;
            return order((int64_t)((uint64_t)long_at(one, at) ^ flip), (int64_t)((uint64_t)long_at(other, other_at) ^ flip));
        }
        case 'F': return compare_doubles((double)float_at(one, at), (double)float_at(other, other_at));
        case 'D': return compare_doubles(double_at(one, at), double_at(other, other_at));
        case 'I':
            if (is_unsigned) return order((uint32_t)int_at(one, at), (uint32_t)int_at(other, other_at));
            return order(int_at(one, at), int_at(other, other_at));
        default: {
            int32_t mask = !is_unsigned ? -1 : elements_of(one) == 'B' ? 0xFF : 0xFFFF;
            return (int_at(one, at) & mask) - (int_at(other, other_at) & mask);
        }
    }
}

// The first place where the two parts are not equal, or -1.
static int32_t first_difference(const struct array *one, int32_t from, const struct array *other, int32_t other_from, int32_t count) {
    for (int32_t i = 0; i < count; i++) {
        if (compare_elements(one, from + i, other, other_from + i, false) != 0) return i;
    }
    return -1;
}

int32_t zjar_slices_mismatch(const struct array *one, int32_t from, int32_t to, const struct array *other, int32_t other_from, int32_t other_to) {
    int32_t length = to - from, other_length = other_to - other_from;
    int32_t both = length < other_length ? length : other_length;
    int32_t at = first_difference(one, from, other, other_from, both);
    return at < 0 && length != other_length ? both : at;
}

static int32_t compare_slices(const struct array *one, int32_t from, int32_t to, const struct array *other, int32_t other_from, int32_t other_to, bool is_unsigned) {
    int32_t length = to - from, other_length = other_to - other_from;
    int32_t at = first_difference(one, from, other, other_from, length < other_length ? length : other_length);
    return at < 0 ? length - other_length : compare_elements(one, from + at, other, other_from + at, is_unsigned);
}

int32_t zjar_slices_compare(const struct array *one, int32_t from, int32_t to, const struct array *other, int32_t other_from, int32_t other_to) {
    return compare_slices(one, from, to, other, other_from, other_to, false);
}

int32_t zjar_slices_compare_unsigned(const struct array *one, int32_t from, int32_t to, const struct array *other, int32_t other_from, int32_t other_to) {
    return compare_slices(one, from, to, other, other_from, other_to, true);
}

static int32_t compare_arrays(const struct array *one, const struct array *other, bool is_unsigned) {
    if (one == NULL || other == NULL) return (one != NULL) - (other != NULL);
    return compare_slices(one, 0, one->length, other, 0, other->length, is_unsigned);
}

int32_t zjar_arrays_compare(const struct array *one, const struct array *other) {
    return compare_arrays(one, other, false);
}

int32_t zjar_arrays_compare_unsigned(const struct array *one, const struct array *other) {
    return compare_arrays(one, other, true);
}

int32_t zjar_arrays_equal(const struct array *one, const struct array *other) {
    if (one == other) return true;
    if (one == NULL || other == NULL || one->object.type != other->object.type || one->length != other->length) return false;
    return first_difference(one, 0, other, 0, one->length) < 0;
}

void zjar_fill_int(struct array *array, int32_t from, int32_t to, int32_t v) {
    char *elements = array->elements;
    for (int32_t i = from; i < to; i++) {
        switch (array->object.type->size) {
            case 1: ((int8_t *)elements)[i] = (int8_t)v; break;
            case 2: ((int16_t *)elements)[i] = (int16_t)v; break;
            default: ((int32_t *)elements)[i] = v;
        }
    }
}

void zjar_fill_long(struct array *array, int32_t from, int32_t to, int64_t v) {
    for (int32_t i = from; i < to; i++) ((int64_t *)array->elements)[i] = v;
}

void zjar_fill_float(struct array *array, int32_t from, int32_t to, float v) {
    for (int32_t i = from; i < to; i++) ((float *)array->elements)[i] = v;
}

void zjar_fill_double(struct array *array, int32_t from, int32_t to, double v) {
    for (int32_t i = from; i < to; i++) ((double *)array->elements)[i] = v;
}

// For qsort. Equal elements cannot be told apart, except that a NaN can have
// other bits, which Java does not promise anything about.
#define ORDER(name, type, compare) \
    static int name(const void *one, const void *other) { \
        return compare(*(const type *)one, *(const type *)other); \
    }
ORDER(order_bytes, int8_t, order)
ORDER(order_chars, uint16_t, order)
ORDER(order_shorts, int16_t, order)
ORDER(order_ints, int32_t, order)
ORDER(order_longs, int64_t, order)
ORDER(order_floats, float, compare_doubles)
ORDER(order_doubles, double, compare_doubles)

void zjar_array_sort(struct array *array, int32_t from, int32_t to) {
    int (*by)(const void *, const void *);
    switch (elements_of(array)) {
        case 'B': by = order_bytes; break;
        case 'C': by = order_chars; break;
        case 'S': by = order_shorts; break;
        case 'I': by = order_ints; break;
        case 'J': by = order_longs; break;
        case 'F': by = order_floats; break;
        default: by = order_doubles;
    }
    size_t size = array->object.type->size;
    qsort(array->elements + (size_t)from * size, (size_t)(to - from), size, by);
}

// The steps are Java's, since the array may not be sorted.
#define SEARCH(name, type, at, compare) \
    int32_t name(const struct array *array, int32_t from, int32_t to, type key) { \
        int32_t low = from, high = to - 1; \
        while (low <= high) { \
            int32_t middle = low + (high - low) / 2; \
            int32_t is = compare(at(array, middle), key); \
            if (is == 0) return middle; \
            if (is < 0) low = middle + 1; \
            else high = middle - 1; \
        } \
        return -(low + 1); \
    }
SEARCH(zjar_search_int, int32_t, int_at, order)
SEARCH(zjar_search_long, int64_t, long_at, order)
SEARCH(zjar_search_float, float, float_at, compare_doubles)
SEARCH(zjar_search_double, double, double_at, compare_doubles)

// Objects that are left are no leaks: the program can still use them.
void zjar_exit(int32_t status) {
    restore_console();
    exit(status);
}

// Runs no hooks and removes no files.
void zjar_halt(int32_t status) {
    fflush(NULL);
    restore_console();
    _exit(status);
}

int32_t zjar_console_exists(void) {
    return isatty(STDIN_FILENO) && isatty(STDOUT_FILENO);
}

// Whether the terminal shows what is typed. Returns whether it did, or an error.
int32_t zjar_console_echo(int32_t on) {
    struct termios now;
    if (tcgetattr(STDIN_FILENO, &now) != 0) return -errno;
    int32_t before = (now.c_lflag & ECHO) != 0;
    if (before == on) return before;
    if (!on) {
        shown_console = now;
        is_console_silent = true;
    }
    now.c_lflag = on ? now.c_lflag | ECHO : now.c_lflag & ~(tcflag_t)ECHO;
    if (tcsetattr(STDIN_FILENO, TCSANOW, &now) != 0) return -errno;
    if (on) is_console_silent = false;
    return before;
}

int64_t zjar_nano_time(void) {
    return (int64_t)clock_gettime_nsec_np(CLOCK_UPTIME_RAW);
}

int64_t zjar_time(void) {
    return (int64_t)(clock_gettime_nsec_np(CLOCK_REALTIME) / 1000000);
}

int64_t zjar_micros(void) {
    return (int64_t)(clock_gettime_nsec_np(CLOCK_REALTIME) / 1000);
}

// The numbers in SystemValues.java say what is asked for.
static struct array *text_of(const char *text) {
    if (text == NULL) return NULL;
    return decode((const unsigned char *)text, (const unsigned char *)text + strlen(text), utf_8);
}

struct array *zjar_system_text(int32_t which) {
    char text[PATH_MAX];
    size_t size = sizeof text;
    // As in Java, not what HOME, USER and TMPDIR say.
    const struct passwd *user = which == 1 || which == 2 ? getpwuid(getuid()) : NULL;
    switch (which) {
        case 0: return text_of(sysctlbyname("kern.osproductversion", text, &size, NULL, 0) == 0 ? text : NULL);
        case 1: return text_of(user == NULL ? "?" : user->pw_name);
        case 2: return text_of(user == NULL ? "?" : user->pw_dir);
        case 3: return text_of(getcwd(text, sizeof text));
        default:
            size = confstr(_CS_DARWIN_USER_TEMP_DIR, text, sizeof text);
            return text_of(size > 0 && size <= sizeof text ? text : P_tmpdir);
    }
}

int64_t zjar_system_number(int32_t which) {
    if (which == 0) return sysconf(_SC_NPROCESSORS_ONLN);
    if (which == 1) return (int64_t)sysconf(_SC_PHYS_PAGES) * sysconf(_SC_PAGESIZE);
    malloc_statistics_t all;
    malloc_zone_statistics(NULL, &all);
    size_t size = which == 2 ? all.size_allocated : all.size_in_use;
#ifdef ZJAR_POOL
    size += blocks * block_size;
    if (which != 2) for (size_t grains = 1; grains <= largest / grain; grains++) {
        size -= (size_t)(rest_of[grains].end - rest_of[grains].at);
        for (const struct hole *hole = holes[grains]; hole != NULL; hole = hole->next) size -= grains * grain;
    }
#endif
    return (int64_t)size;
}

// The files of FileCalls.java. An error is its number with a minus.
static char *path_of(const struct array *path) {
    size_t size = (size_t)encode(path, utf_8, NULL);
    char *text = malloc(size + 1);
    if (text == NULL) out_of_memory();
    encode(path, utf_8, (unsigned char *)text);
    text[size] = 0;
    return text;
}

// The text with each character and its marks in one, or apart, as macOS has the
// names of files. CoreFoundation does this, as in Java. It is only loaded for a
// name that is not ASCII.
struct array *zjar_path_marks(const struct array *string, int32_t apart) {
    void *library = dlopen("/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation", RTLD_LAZY);
    if (library == NULL) return kept((struct array *)string);
    typedef struct { long at, size; } range;
    void *(*make)(void *, long) = (void *(*)(void *, long))dlsym(library, "CFStringCreateMutable");
    void (*append)(void *, const uint16_t *, long) = (void (*)(void *, const uint16_t *, long))dlsym(library, "CFStringAppendCharacters");
    void (*change)(void *, long) = (void (*)(void *, long))dlsym(library, "CFStringNormalize");
    long (*size)(const void *) = (long (*)(const void *))dlsym(library, "CFStringGetLength");
    void (*get)(const void *, range, uint16_t *) = (void (*)(const void *, range, uint16_t *))dlsym(library, "CFStringGetCharacters");
    void (*release)(const void *) = (void (*)(const void *))dlsym(library, "CFRelease");
    void *text = make(NULL, 0);
    append(text, units_of(string), string->length);
    enum { form_d = 0, form_c = 2 };
    change(text, apart ? form_d : form_c);
    long length = size(text);
    struct array *result = new_string((size_t)length);
    get(text, (range){ 0, length }, (uint16_t *)result->elements);
    release(text);
    return result;
}

static int32_t failure(char *path, bool failed) {
    int error = errno;
    free(path);
    return failed ? -error : 0;
}

// A program may have 256 files open at first. Java asks for more when it starts.
static bool more_files(void) {
    struct rlimit limit;
    if (getrlimit(RLIMIT_NOFILE, &limit) != 0 || limit.rlim_cur >= OPEN_MAX) return false;
    limit.rlim_cur = limit.rlim_max < OPEN_MAX ? limit.rlim_max : OPEN_MAX;
    return setrlimit(RLIMIT_NOFILE, &limit) == 0;
}

static int opened(char *text, int flags, mode_t mode) {
    int file;
    struct thread *self = leave_turn();
    do file = open(text, flags | O_CLOEXEC, mode);
    while (file < 0 && (errno == EINTR || (errno == EMFILE && more_files())));
    enter_turn(self);
    return file;
}

int32_t zjar_file_open(const struct array *path, int32_t how) {
    static const int flags[] = { O_RDONLY, O_WRONLY | O_CREAT | O_TRUNC, O_WRONLY | O_CREAT | O_APPEND, O_RDWR | O_CREAT | O_EXCL,
        O_RDWR | O_CREAT, O_RDWR | O_CREAT | O_SYNC, O_RDWR | O_CREAT | O_DSYNC };
    char *text = path_of(path);
    int file = opened(text, flags[how], 0666);
    int32_t failed = failure(text, file < 0);
    struct stat status;
    if (file >= 0 && how == 0 && fstat(file, &status) == 0 && S_ISDIR(status.st_mode)) {
        close(file);
        return -EISDIR;
    }
    return file < 0 ? failed : file;
}

// The numbers 0, 1 and 2 stay in use, so that no other file gets them.
int32_t zjar_file_close(int32_t file) {
    if (file <= 2) {
        int nothing = open("/dev/null", O_RDWR);
        if (nothing < 0) return -errno;
        dup2(nothing, file);
        if (nothing > 2) close(nothing);
        return 0;
    }
    return close(file) == 0 || errno == EINTR ? 0 : -errno;
}

int32_t zjar_file_sync(int32_t file) {
    struct thread *self = leave_turn();
    int failed = fsync(file);
    enter_turn(self);
    return failed == 0 ? 0 : -errno;
}

void zjar_fill_random(struct array *bytes) {
    arc4random_buf(bytes->elements, (size_t)bytes->length);
}

int32_t zjar_file_read(int32_t file, struct array *bytes, int32_t offset, int32_t count) {
    ssize_t size;
    struct thread *self = leave_turn();
    do size = read(file, bytes->elements + offset, (size_t)count);
    while (size < 0 && errno == EINTR);
    enter_turn(self);
    return size < 0 ? -errno : (int32_t)size;
}

int32_t zjar_file_write(int32_t file, const struct array *bytes, int32_t offset, int32_t count) {
    while (count > 0) {
        struct thread *self = leave_turn();
        ssize_t size = write(file, bytes->elements + offset, (size_t)count);
        enter_turn(self);
        if (size < 0 && errno != EINTR) return -errno;
        if (size > 0) {
            offset += (int32_t)size;
            count -= (int32_t)size;
        }
    }
    return 0;
}

int64_t zjar_file_move(int32_t file, int64_t by) {
    off_t to = lseek(file, by, SEEK_CUR);
    return to < 0 ? -errno : to;
}

int32_t zjar_file_read_at(int32_t file, struct array *bytes, int32_t offset, int32_t count, int64_t at) {
    ssize_t size;
    struct thread *self = leave_turn();
    do size = pread(file, bytes->elements + offset, (size_t)count, at);
    while (size < 0 && errno == EINTR);
    enter_turn(self);
    return size < 0 ? -errno : (int32_t)size;
}

int32_t zjar_file_write_at(int32_t file, const struct array *bytes, int32_t offset, int32_t count, int64_t at) {
    while (count > 0) {
        struct thread *self = leave_turn();
        ssize_t size = pwrite(file, bytes->elements + offset, (size_t)count, at);
        enter_turn(self);
        if (size < 0 && errno != EINTR) return -errno;
        if (size > 0) {
            offset += (int32_t)size;
            count -= (int32_t)size;
            at += size;
        }
    }
    return 0;
}

int64_t zjar_file_seek(int32_t file, int64_t to) {
    off_t at = lseek(file, to, SEEK_SET);
    return at < 0 ? -errno : at;
}

int64_t zjar_file_length(int32_t file) {
    struct stat status;
    return fstat(file, &status) != 0 ? -errno : status.st_size;
}

int32_t zjar_file_set_length(int32_t file, int64_t length) {
    int failed;
    do failed = ftruncate(file, length);
    while (failed != 0 && errno == EINTR);
    return failed == 0 ? 0 : -errno;
}

int32_t zjar_file_identity(int32_t file, struct array *into) {
    struct stat status;
    if (fstat(file, &status) != 0) return -errno;
    int64_t *both = (int64_t *)into->elements;
    both[0] = status.st_dev;
    both[1] = (int64_t)status.st_ino;
    return 0;
}

// The largest size, and 0 as in Java, stand for all that follows.
int32_t zjar_file_lock(int32_t file, int64_t from, int64_t size, int32_t kind, int32_t waits) {
    static const short kinds[] = { F_UNLCK, F_RDLCK, F_WRLCK };
    struct flock lock = { .l_start = from, .l_len = size == INT64_MAX ? 0 : size, .l_type = kinds[kind], .l_whence = SEEK_SET };
    int failed;
    struct thread *self = leave_turn();
    do failed = fcntl(file, waits ? F_SETLKW : F_SETLK, &lock);
    while (failed != 0 && errno == EINTR);
    enter_turn(self);
    return failed == 0 ? 1 : !waits && (errno == EAGAIN || errno == EACCES) ? 0 : -errno;
}

int32_t zjar_file_available(int32_t file) {
    int32_t there = available(file);
    return there < 0 ? -errno : there;
}

static int64_t bytes_of(uint64_t blocks, uint32_t size) {
    uint64_t all;
    return __builtin_mul_overflow(blocks, (uint64_t)size, &all) || all > INT64_MAX ? INT64_MAX : (int64_t)all;
}

int64_t zjar_file_state(const struct array *path, int32_t which) {
    if (which > 3) {
        struct statfs store;
        char *place = path_of(path);
        bool known = statfs(place, &store) == 0;
        free(place);
        return known ? bytes_of(which == 4 ? store.f_blocks : which == 5 ? store.f_bfree : store.f_bavail, store.f_bsize) : 0;
    }
    struct stat status;
    char *text = path_of(path);
    bool there = stat(text, &status) == 0;
    free(text);
    if (!there) return 0;
    switch (which) {
        case 0: return S_ISDIR(status.st_mode) ? 3 : S_ISREG(status.st_mode) ? 2 : 1;
        case 1: return status.st_size;
        case 2: return (int64_t)status.st_mtimespec.tv_sec * 1000 + status.st_mtimespec.tv_nsec / 1000000;
        default: return status.st_mode & 07777;
    }
}

int32_t zjar_file_may(const struct array *path, int32_t what) {
    char *text = path_of(path);
    bool may = access(text, what) == 0;
    free(text);
    return may;
}

// A signal can come at any time, so an entry is complete before it is in the list.
static struct removed { struct removed *next; char *path; } *volatile removed_at_exit;

static void remove_files(void) {
    for (const struct removed *it = removed_at_exit; it != NULL; it = it->next) {
        if (unlink(it->path) != 0) rmdir(it->path);
    }
}

int32_t zjar_file_change(const struct array *path, int32_t what, int64_t value) {
    char *text = path_of(path);
    if (what == 0) return failure(text, mkdir(text, 0777) != 0);
    if (what == 1) return failure(text, remove(text) != 0);
    if (what == 2) return failure(text, chmod(text, (mode_t)value) != 0);
    if (what == 3) {
        struct timespec times[2] = { { .tv_nsec = UTIME_OMIT }, { .tv_sec = value / 1000, .tv_nsec = value % 1000 * 1000000 } };
        return failure(text, utimensat(AT_FDCWD, text, times, 0) != 0);
    }
    if (removed_at_exit == NULL) atexit(remove_files);
    struct removed *more = malloc(sizeof *more);
    if (more == NULL) out_of_memory();
    *more = (struct removed){ .next = removed_at_exit, .path = text };
    removed_at_exit = more;
    return 0;
}

// As in Java, these signals end the program in order: its hooks run, and its
// files for `deleteOnExit` go. Calls only what a handler may call.
static void end_by_signal(int number) {
    int error = errno;
    restore_console();
    if (!has_listener) {
        remove_files();
        _exit(128 + number);
    }
    char which = (char)number;
    (void)!write(signal_pipe[1], &which, 1);
    errno = error;
}

// A signal that whoever started the program ignores, as `nohup` does, stays ignored.
static void handle_signals(void) {
    static const int ending[] = { SIGHUP, SIGINT, SIGTERM };
    struct sigaction now, ours = { .sa_handler = end_by_signal, .sa_flags = SA_RESTART };
    sigfillset(&ours.sa_mask);
    for (size_t i = 0; i < sizeof ending / sizeof *ending; i++) {
        if (sigaction(ending[i], NULL, &now) == 0 && now.sa_handler != SIG_IGN) sigaction(ending[i], &ours, NULL);
    }
}

int32_t zjar_file_rename(const struct array *from, const struct array *to) {
    char *old = path_of(from), *new = path_of(to);
    bool failed = rename(old, new) != 0;
    int32_t result = failure(old, failed);
    free(new);
    return result;
}

static struct array *names_in(char *text, int32_t *error) {
    DIR *directory = opendir(text);
    int failed = errno;
    free(text);
    if (directory == NULL) {
        *error = -failed;
        return NULL;
    }
    char *names = NULL;
    size_t size = 0;
    for (struct dirent *entry; (entry = readdir(directory)) != NULL;) {
        if (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0) continue;
        size_t length = strlen(entry->d_name);
        char *more = realloc(names, size + length + 2);
        if (more == NULL) out_of_memory();
        names = more;
        memcpy(names + size, entry->d_name, length);
        memcpy(names + size + length, "/", 2);
        size += length + 1;
    }
    closedir(directory);
    struct array *all = text_of(names == NULL ? "" : names);
    free(names);
    return all;
}

static struct array *shown(struct array *name) {
    if (name == NULL) return NULL;
    for (int32_t i = 0; i < name->length; i++) {
        if (units_of(name)[i] < 0x80) continue;
        struct array *whole = zjar_path_marks(name, false);
        zjar_free(&name->object);
        return whole;
    }
    return name;
}

struct array *zjar_file_names(const struct array *path) {
    int32_t error;
    return shown(names_in(path_of(path), &error));
}

static struct array *real_of(char *text, int32_t *error) {
    char real[PATH_MAX];
    bool there = realpath(text, real) != NULL;
    *error = failure(text, !there);
    return text_of(there ? real : NULL);
}

struct array *zjar_file_real(const struct array *path) {
    int32_t error;
    return shown(real_of(path_of(path), &error));
}

struct array *zjar_file_problem(int32_t error) {
    return text_of(strerror(error));
}

// The files of PathCalls.java.
// The empty path is the directory where the program is.
static char *place_of(const struct array *path) {
    char *text = path_of(path);
    if (*text != 0) return text;
    free(text);
    text = strdup(".");
    if (text == NULL) out_of_memory();
    return text;
}

int32_t zjar_path_open(const struct array *path, int32_t how, int32_t mode) {
    static const int also[] = { 0, 0, O_APPEND, O_TRUNC, O_CREAT, O_CREAT | O_EXCL, O_SYNC, O_DSYNC, O_NOFOLLOW };
    int flags = (how & 3) == 3 ? O_RDWR : how & 2 ? O_WRONLY : O_RDONLY;
    for (int bit = 2; bit < 9; bit++) flags |= how >> bit & 1 ? also[bit] : 0;
    char *text = place_of(path);
    int file = opened(text, flags, (mode_t)mode);
    int32_t failed = failure(text, file < 0);
    return file < 0 ? failed : file;
}

int64_t zjar_path_size(int32_t file) {
    struct stat status;
    return fstat(file, &status) == 0 ? status.st_size : -errno;
}

int32_t zjar_path_state(const struct array *path, int32_t follow, struct array *into) {
    struct stat status;
    char *text = place_of(path);
    int32_t failed = failure(text, (follow ? stat : lstat)(text, &status) != 0);
    if (failed != 0) return failed;
    const int64_t all[] = {
        status.st_mode, status.st_size, status.st_mtimespec.tv_sec, status.st_mtimespec.tv_nsec, status.st_atimespec.tv_sec, status.st_atimespec.tv_nsec,
        status.st_birthtimespec.tv_sec, status.st_birthtimespec.tv_nsec, status.st_dev, (int64_t)status.st_ino,
        status.st_uid, status.st_gid, status.st_nlink, status.st_rdev, status.st_ctimespec.tv_sec, status.st_ctimespec.tv_nsec,
    };
    memcpy(into->elements, all, sizeof all);
    return 0;
}

int32_t zjar_path_access(const struct array *path, int32_t what) {
    char *text = place_of(path);
    return failure(text, access(text, what) != 0);
}

int32_t zjar_path_change(const struct array *path, int32_t what, int32_t mode) {
    char *text = place_of(path);
    switch (what) {
        case 0: return failure(text, mkdir(text, (mode_t)mode) != 0);
        case 1: return failure(text, rmdir(text) != 0);
        case 2: return failure(text, unlink(text) != 0);
        default: return failure(text, chmod(text, (mode_t)mode) != 0);
    }
}

int32_t zjar_path_set(const struct array *path, int32_t what, int32_t value, int32_t follow) {
    char *text = place_of(path);
    if (what == 0 && !follow) {
        int file = opened(text, O_RDONLY | O_NOFOLLOW, 0);
        int32_t failed = file < 0 || fchmod(file, (mode_t)value & 07777) != 0 ? -errno : 0;
        if (file >= 0) close(file);
        free(text);
        return failed;
    }
    if (what == 0) return failure(text, chmod(text, (mode_t)value & 07777) != 0);
    uid_t user = what == 1 ? (uid_t)value : (uid_t)-1;
    gid_t group = what == 2 ? (gid_t)value : (gid_t)-1;
    return failure(text, (follow ? chown : lchown)(text, user, group) != 0);
}

struct array *zjar_owner_name(int32_t id, int32_t group) {
    char text[16384];
    struct passwd user, *known_user = NULL;
    struct group it, *known = NULL;
    if (group) return text_of(getgrgid_r((gid_t)id, &it, text, sizeof text, &known) == 0 && known != NULL ? it.gr_name : NULL);
    return text_of(getpwuid_r((uid_t)id, &user, text, sizeof text, &known_user) == 0 && known_user != NULL ? user.pw_name : NULL);
}

int64_t zjar_owner_number(const struct array *name, int32_t group) {
    char text[16384];
    struct passwd user, *known_user = NULL;
    struct group it, *known = NULL;
    char *wanted = path_of(name);
    int64_t found = INT64_MIN;
    if (group) {
        if (getgrnam_r(wanted, &it, text, sizeof text, &known) == 0 && known != NULL) found = (int32_t)it.gr_gid;
    } else if (getpwnam_r(wanted, &user, text, sizeof text, &known_user) == 0 && known_user != NULL) found = (int32_t)user.pw_uid;
    free(wanted);
    return found;
}

// Of <sys/xattr.h>, which the compiler does not bring along.
ssize_t flistxattr(int file, char *names, size_t size, int options);
ssize_t fgetxattr(int file, const char *name, void *value, size_t size, uint32_t position, int options);
int fsetxattr(int file, const char *name, const void *value, size_t size, uint32_t position, int options);
int fremovexattr(int file, const char *name, int options);

// An error of the attribute, and not of the file, is a thousand further down.
static int32_t of_it(int file, ssize_t result) {
    int error = errno;
    close(file);
    return result < 0 ? -error - 1000 : (int32_t)result;
}

static int with_attributes(const struct array *path, int32_t follow) {
    char *text = place_of(path);
    int file = opened(text, O_RDONLY | (follow ? 0 : O_NOFOLLOW), 0);
    int32_t failed = failure(text, file < 0);
    return file < 0 ? failed : file;
}

struct array *zjar_attribute_names(const struct array *path, int32_t follow, struct array *error) {
    int32_t *failed = (int32_t *)error->elements;
    int file = with_attributes(path, follow);
    if (file < 0) {
        *failed = file;
        return NULL;
    }
    char *names = NULL;
    ssize_t size;
    do {
        size = flistxattr(file, NULL, 0, 0);
        if (size < 0) break;
        free(names);
        names = malloc((size_t)size + 1);
        if (names == NULL) out_of_memory();
        size = flistxattr(file, names, (size_t)size, 0);
    } while (size < 0 && errno == ERANGE);
    *failed = of_it(file, size);
    struct array *result = size < 0 ? NULL : decode((const unsigned char *)names, (const unsigned char *)names + size, utf_8);
    free(names);
    return result;
}

int32_t zjar_attribute_get(const struct array *path, int32_t follow, const struct array *name, struct array *into) {
    int file = with_attributes(path, follow);
    if (file < 0) return file;
    char *text = path_of(name);
    // For a length of 0 the system gives the size, which is more than there is place.
    ssize_t size = fgetxattr(file, text, into == NULL ? NULL : into->elements, into == NULL ? 0 : (size_t)into->length, 0, 0);
    int error = errno;
    if (into != NULL && size > into->length) {
        size = -1;
        error = ERANGE;
    }
    free(text);
    errno = error;
    return of_it(file, size);
}

int32_t zjar_attribute_put(const struct array *path, int32_t follow, const struct array *name, const struct array *bytes) {
    int file = with_attributes(path, follow);
    if (file < 0) return file;
    char *text = path_of(name);
    int result = fsetxattr(file, text, bytes->elements, (size_t)bytes->length, 0, 0);
    int error = errno;
    free(text);
    errno = error;
    return of_it(file, result);
}

int32_t zjar_attribute_remove(const struct array *path, int32_t follow, const struct array *name) {
    int file = with_attributes(path, follow);
    if (file < 0) return file;
    char *text = path_of(name);
    int result = fremovexattr(file, text, 0);
    int error = errno;
    free(text);
    errno = error;
    return of_it(file, result);
}

struct array *zjar_store_about(const struct array *path, struct array *numbers, struct array *error) {
    struct statfs store;
    char *text = place_of(path);
    int32_t failed = failure(text, statfs(text, &store) != 0);
    *(int32_t *)error->elements = failed;
    if (failed != 0) return NULL;
    const int64_t all[] = {
        bytes_of(store.f_blocks, store.f_bsize), bytes_of(store.f_bavail, store.f_bsize), bytes_of(store.f_bfree, store.f_bsize), store.f_bsize, (store.f_flags & MNT_RDONLY) != 0,
    };
    memcpy(numbers->elements, all, sizeof all);
    char texts[2 * MAXPATHLEN + MFSTYPENAMELEN + 3];
    int size = snprintf(texts, sizeof texts, "%s%c%s%c%s", store.f_mntonname, 0, store.f_mntfromname, 0, store.f_fstypename);
    return decode((const unsigned char *)texts, (const unsigned char *)texts + size, utf_8);
}

struct array *zjar_store_places(void) {
    struct statfs *all;
    int count = getmntinfo_r_np(&all, MNT_NOWAIT);
    size_t size = 0;
    for (int i = 0; i < count; i++) size += strlen(all[i].f_mntonname) + 1;
    char *places = malloc(size + 1), *at = places;
    if (places == NULL) out_of_memory();
    for (int i = 0; i < count; i++) at = stpcpy(at, all[i].f_mntonname) + 1;
    if (count > 0) free(all);
    struct array *result = decode((const unsigned char *)places, (const unsigned char *)places + size, utf_8);
    free(places);
    return result;
}

// Only loaded for a program that asks.
struct array *zjar_path_content_type(const struct array *after) {
    void *library = dlopen("/System/Library/Frameworks/CoreServices.framework/CoreServices", RTLD_LAZY);
    if (library == NULL) return NULL;
    const void *(*make)(const void *, const uint16_t *, long) = (const void *(*)(const void *, const uint16_t *, long))dlsym(library, "CFStringCreateWithCharacters");
    long (*length)(const void *) = (long (*)(const void *))dlsym(library, "CFStringGetLength");
    bool (*get)(const void *, char *, long, uint32_t) = (bool (*)(const void *, char *, long, uint32_t))dlsym(library, "CFStringGetCString");
    void (*release)(const void *) = (void (*)(const void *))dlsym(library, "CFRelease");
    const void *(*type_of)(const void *, const void *, const void *) = (const void *(*)(const void *, const void *, const void *))dlsym(library, "UTTypeCreatePreferredIdentifierForTag");
    const void *(*tag_of)(const void *, const void *) = (const void *(*)(const void *, const void *))dlsym(library, "UTTypeCopyPreferredTagWithClass");
    const void **extension = dlsym(library, "kUTTagClassFilenameExtension"), **mime = dlsym(library, "kUTTagClassMIMEType");
    if (make == NULL || length == NULL || get == NULL || release == NULL || type_of == NULL || tag_of == NULL || extension == NULL || mime == NULL) return NULL;
    const void *text = make(NULL, units_of(after), after->length);
    const void *type = text == NULL ? NULL : type_of(*extension, text, NULL);
    const void *tag = type == NULL ? NULL : tag_of(type, *mime);
    struct array *result = NULL;
    char found[1024];
    enum { as_utf_8 = 0x08000100 };
    if (tag != NULL && length(tag) > 0 && get(tag, found, sizeof found, as_utf_8)) result = text_of(found);
    if (tag != NULL) release(tag);
    if (type != NULL) release(type);
    if (text != NULL) release(text);
    return result;
}

int32_t zjar_path_times(const struct array *path, int32_t follow, const struct array *times) {
    const int64_t *all = (const int64_t *)times->elements;
    struct timespec both[2] = { { .tv_sec = all[0], .tv_nsec = all[1] }, { .tv_sec = all[2], .tv_nsec = all[3] } };
    // As in Java, a time of a link itself has no more than microseconds.
    char *text = place_of(path);
    struct stat status;
    if (!follow && lstat(text, &status) == 0 && S_ISLNK(status.st_mode)) for (int i = 0; i < 2; i++) both[i].tv_nsec -= both[i].tv_nsec % 1000;
    return failure(text, utimensat(AT_FDCWD, text, both, follow ? 0 : AT_SYMLINK_NOFOLLOW) != 0);
}

int32_t zjar_path_both(const struct array *from, const struct array *to, int32_t what) {
    static int (*const calls[])(const char *, const char *) = { rename, link, symlink };
    char *old = what == 2 ? path_of(from) : place_of(from), *new = place_of(to);
    int32_t result = failure(old, calls[what](old, new) != 0);
    free(new);
    return result;
}

struct array *zjar_path_names(const struct array *path, struct array *error) {
    return names_in(place_of(path), (int32_t *)error->elements);
}

struct array *zjar_path_target(const struct array *path, struct array *error) {
    char target[PATH_MAX + 1];
    char *text = place_of(path);
    ssize_t size = readlink(text, target, PATH_MAX);
    *(int32_t *)error->elements = failure(text, size < 0);
    if (size < 0) return NULL;
    target[size] = 0;
    return text_of(target);
}

struct array *zjar_path_real(const struct array *path, struct array *error) {
    return real_of(place_of(path), (int32_t *)error->elements);
}

// As Java finds the zone of the system: TZ, or else what /etc/localtime links to.
// With `offset`, how far the clock of the system is from UTC now.
struct array *zjar_system_zone(int32_t offset) {
    char text[PATH_MAX];
    if (offset) {
        time_t now = time(NULL);
        struct tm local;
        if (localtime_r(&now, &local) == NULL || local.tm_gmtoff == 0) return text_of("GMT");
        long minutes = labs(local.tm_gmtoff) / 60;
        snprintf(text, sizeof text, "GMT%c%02ld:%02ld", local.tm_gmtoff < 0 ? '-' : '+', minutes / 60, minutes % 60);
        return text_of(text);
    }
    const char *zone = getenv("TZ");
    if (zone == NULL || *zone == '\0') {
        ssize_t size = readlink("/etc/localtime", text, sizeof text - 1);
        if (size < 0) return NULL;
        text[size] = '\0';
        zone = strstr(text, "zoneinfo/");
        return zone == NULL ? NULL : text_of(zone + strlen("zoneinfo/"));
    }
    return text_of(*zone == ':' ? zone + 1 : zone);
}

// The addresses with that name, first those of IPv4: for each its size, its bytes
// and the four of its scope. Returns how many bytes that takes, which can be more
// than there are, or the error with a minus.
int32_t zjar_net_find(const struct array *name, struct array *found) {
    char *text = path_of(name);
    struct addrinfo wanted = { .ai_family = AF_UNSPEC, .ai_socktype = SOCK_STREAM }, *all = NULL;
    struct thread *self = leave_turn();
    int error = getaddrinfo(text, NULL, &wanted, &all);
    enter_turn(self);
    free(text);
    if (error != 0) return -error;
    int32_t size = 0;
    for (int family = AF_INET, pass = 0; pass < 2; family = AF_INET6, pass++) {
        for (const struct addrinfo *at = all; at != NULL; at = at->ai_next) {
            if (at->ai_family != family) continue;
            char one[21] = { family == AF_INET ? 4 : 16 };
            if (family == AF_INET) memcpy(one + 1, &((const struct sockaddr_in *)at->ai_addr)->sin_addr, 4);
            else {
                const struct sockaddr_in6 *address = (const struct sockaddr_in6 *)at->ai_addr;
                memcpy(one + 1, &address->sin6_addr, 16);
                uint32_t scope = htonl(address->sin6_scope_id);
                memcpy(one + 17, &scope, 4);
            }
            int32_t one_size = one[0] + 5;
            if (size + one_size <= found->length) memcpy(found->elements + size, one, (size_t)one_size);
            size += one_size;
        }
    }
    freeaddrinfo(all);
    return size;
}

struct array *zjar_net_problem(int32_t error) {
    return text_of(gai_strerror(error));
}

struct array *zjar_net_name(const struct array *address) {
    union { struct sockaddr any; struct sockaddr_in four; struct sockaddr_in6 six; } place = { 0 };
    if (address->length == 4) {
        place.four = (struct sockaddr_in){ .sin_len = sizeof place.four, .sin_family = AF_INET };
        memcpy(&place.four.sin_addr, address->elements, 4);
    } else {
        place.six = (struct sockaddr_in6){ .sin6_len = sizeof place.six, .sin6_family = AF_INET6 };
        memcpy(&place.six.sin6_addr, address->elements, 16);
    }
    char name[NI_MAXHOST];
    struct thread *self = leave_turn();
    int error = getnameinfo(&place.any, place.any.sa_len, name, sizeof name, NULL, 0, NI_NAMEREQD);
    enter_turn(self);
    return error == 0 ? text_of(name) : NULL;
}

struct array *zjar_net_own_name(void) {
    char name[NI_MAXHOST];
    return text_of(gethostname(name, sizeof name) == 0 ? name : "localhost");
}

int32_t zjar_net_scope(const struct array *name) {
    char *text = path_of(name);
    unsigned number = if_nametoindex(text);
    free(text);
    return (int32_t)number;
}

// The addresses of the network interfaces, as InetCalls.java says.
int32_t zjar_net_interfaces(struct array *found) {
    struct ifaddrs *all;
    if (getifaddrs(&all) != 0) return -errno;
    int32_t size = 0;
    for (int family = AF_INET, pass = 0; pass < 2; family = AF_INET6, pass++) {
        for (const struct ifaddrs *at = all; at != NULL; at = at->ifa_next) {
            if (at->ifa_addr == NULL || at->ifa_addr->sa_family != family) continue;
            unsigned char one[4 + 3 + 16 + 4 + 1 + IFNAMSIZ] = { 0 }, *to = one + 7;
            uint32_t number = htonl(if_nametoindex(at->ifa_name));
            memcpy(one, &number, 4);
            int length = family == AF_INET ? 4 : 16;
            const void *address = family == AF_INET ? (const void *)&((const struct sockaddr_in *)at->ifa_addr)->sin_addr : &((const struct sockaddr_in6 *)at->ifa_addr)->sin6_addr;
            memcpy(to, address, (size_t)length);
            // The system keeps the interface in the address of one that is for a link only.
            if (family == AF_INET6 && IN6_IS_ADDR_LINKLOCAL((const struct in6_addr *)address)) to[2] = to[3] = 0;
            to += length;
            one[6] = (unsigned char)length;
            if (at->ifa_netmask != NULL) {
                const unsigned char *mask = family == AF_INET ? (const unsigned char *)&((const struct sockaddr_in *)at->ifa_netmask)->sin_addr : (const unsigned char *)&((const struct sockaddr_in6 *)at->ifa_netmask)->sin6_addr;
                while (one[4] < length * 8 && mask[one[4] / 8] & 0x80 >> one[4] % 8) one[4]++;
            }
            if (family == AF_INET && at->ifa_flags & IFF_BROADCAST && at->ifa_dstaddr != NULL) {
                one[5] = 1;
                memcpy(to, &((const struct sockaddr_in *)at->ifa_dstaddr)->sin_addr, 4);
            }
            to += 4;
            size_t name = strnlen(at->ifa_name, IFNAMSIZ);
            *to++ = (unsigned char)name;
            memcpy(to, at->ifa_name, name);
            int32_t one_size = (int32_t)(to + name - one);
            if (size + one_size <= found->length) memcpy(found->elements + size, one, (size_t)one_size);
            size += one_size;
        }
    }
    freeifaddrs(all);
    return size;
}

int32_t zjar_net_about(const struct array *name, int32_t what) {
    static const int flags[] = { IFF_UP | IFF_RUNNING, IFF_LOOPBACK, IFF_POINTOPOINT, IFF_MULTICAST };
    char *text = path_of(name);
    struct ifreq request = { 0 };
    strlcpy(request.ifr_name, text, sizeof request.ifr_name);
    free(text);
    int file = socket(AF_INET, SOCK_DGRAM, 0);
    if (file < 0) return -errno;
    int32_t result = ioctl(file, what == 4 ? SIOCGIFMTU : SIOCGIFFLAGS, &request) != 0 ? -errno
        : what == 4 ? request.ifr_mtu : (request.ifr_flags & flags[what]) == flags[what];
    close(file);
    return result;
}

int32_t zjar_net_hardware(const struct array *name, struct array *found) {
    struct ifaddrs *all;
    if (getifaddrs(&all) != 0) return -errno;
    char *text = path_of(name);
    int32_t size = 0;
    for (const struct ifaddrs *at = all; at != NULL; at = at->ifa_next) {
        if (at->ifa_addr == NULL || at->ifa_addr->sa_family != AF_LINK || strcmp(at->ifa_name, text) != 0) continue;
        const struct sockaddr_dl *link = (const struct sockaddr_dl *)at->ifa_addr;
        if (link->sdl_alen > found->length) continue;
        size = link->sdl_alen;
        memcpy(found->elements, LLADDR(link), (size_t)size);
    }
    free(text);
    freeifaddrs(all);
    return size;
}

// The connections of SocketCalls.java. No call to the system blocks, so a thread
// waits in two places only, and there without the turn.
enum { socket_late = -1000, socket_closed = -1001 };
int32_t zjar_process_pipe(struct array *ends);

#ifdef ZJAR_THREADS
// Who waits for which connection. Needs the turn.
static struct waiter {
    struct waiter *next;
    int file, bell;
    bool closed;
} *waiters;
#endif

// What ends the wait of a thread, or the next one, when another thread rings it.
int32_t zjar_socket_bell(void) {
    int bell;
    do bell = kqueue();
    while (bell < 0 && errno == EMFILE && more_files());
    if (bell < 0) return -errno;
    struct kevent event;
    EV_SET(&event, 0, EVFILT_USER, EV_ADD | EV_CLEAR, 0, 0, NULL);
    if (kevent(bell, &event, 1, NULL, 0, NULL) == 0) return bell;
    int error = errno;
    close(bell);
    return -error;
}

void zjar_socket_ring(int32_t bell) {
    struct kevent event;
    EV_SET(&event, 0, EVFILT_USER, 0, NOTE_TRIGGER, 0, NULL);
    kevent(bell, &event, 1, NULL, 0, NULL);
}

// The end of that many milliseconds, or 0 if they are.
static uint64_t end_of(int32_t millis) {
    return millis == 0 ? 0 : clock_gettime_nsec_np(CLOCK_UPTIME_RAW) + (uint64_t)millis * 1000000;
}

static int poll_until(struct pollfd *all, nfds_t count, uint64_t end) {
    struct thread *thread = leave_turn();
    int found;
    do {
        int millis = -1;
        if (end != 0) {
            uint64_t now = clock_gettime_nsec_np(CLOCK_UPTIME_RAW);
            millis = now >= end ? 0 : (int)((end - now + 999999) / 1000000);
        }
        found = poll(all, count, millis);
    } while (found < 0 && errno == EINTR);
    enter_turn(thread);
    return found;
}

// An interrupt ends it too if `interrupts` says so.
static int32_t wait_for(int32_t file, short events, uint64_t end, bool interrupts) {
    struct pollfd all[2] = { { .fd = file, .events = events } };
    nfds_t count = 1;
#ifdef ZJAR_THREADS
    int bell = zjar_socket_bell();
    if (bell < 0) return bell;
    struct waiter self = { waiters, file, bell, false };
    waiters = &self;
    all[count++] = (struct pollfd){ .fd = bell, .events = POLLIN };
    if (interrupts) current->events = bell;
#else
    (void)interrupts;
#endif
    int found = poll_until(all, count, end);
    int32_t result = found > 0 ? 0 : found == 0 ? socket_late : -errno;
#ifdef ZJAR_THREADS
    struct waiter **at = &waiters;
    while (*at != &self) at = &(*at)->next;
    *at = self.next;
    if (interrupts) current->events = 0;
    close(bell);
    if (self.closed) return socket_closed;
#endif
    return result;
}

void zjar_socket_close(int32_t file) {
#ifdef ZJAR_THREADS
    for (struct waiter *at = waiters; at != NULL; at = at->next) {
        if (at->file != file) continue;
        at->closed = true;
        zjar_socket_ring(at->bell);
    }
#endif
    close(file);
}

static bool must_wait(void) {
    return errno == EAGAIN || errno == EINTR;
}

union peer {
    struct sockaddr any;
    struct sockaddr_in four;
    struct sockaddr_in6 six;
};

// IPv4 has addresses in IPv6, so one kind of connection does for both. Only a
// channel can ask for one that is of IPv4 alone.
static bool is_four(int file) {
    union peer place;
    socklen_t size = sizeof place;
    return getsockname(file, &place.any, &size) == 0 && place.any.sa_family == AF_INET;
}

static union peer socket_place(int file, const struct array *address, int32_t scope, int32_t port) {
    static const char any[4];
    union peer place = { .six = { .sin6_len = sizeof place.six, .sin6_family = AF_INET6, .sin6_port = htons((uint16_t)port) } };
    if (is_four(file)) {
        place = (union peer){ .four = { .sin_len = sizeof place.four, .sin_family = AF_INET, .sin_port = htons((uint16_t)port) } };
        memcpy(&place.four.sin_addr, address->elements + address->length - 4, 4);
    } else if (address->length == 16) {
        memcpy(&place.six.sin6_addr, address->elements, 16);
        place.six.sin6_scope_id = scope > 0 ? (uint32_t)scope : 0;
    } else if (memcmp(address->elements, any, 4) != 0) {
        place.six.sin6_addr.s6_addr[10] = place.six.sin6_addr.s6_addr[11] = 0xFF;
        memcpy(&place.six.sin6_addr.s6_addr[12], address->elements, 4);
    }
    return place;
}

static int32_t ready_socket(int file) {
    int on = 1;
    if (fcntl(file, F_SETFD, FD_CLOEXEC) == 0 && ioctl(file, FIONBIO, &on) == 0) return file;
    int error = errno;
    close(file);
    return -error;
}

// With a kind of Connection.java.
int32_t zjar_socket_open(int32_t kind, bool four) {
    // As in Java, there is room for the longest datagram.
    int file, off = 0, on = 1, longest = 65527;
    do file = socket(four ? AF_INET : AF_INET6, kind == 2 ? SOCK_DGRAM : SOCK_STREAM, 0);
    while (file < 0 && errno == EMFILE && more_files());
    if (file < 0) return -errno;
    if ((!four && setsockopt(file, IPPROTO_IPV6, IPV6_V6ONLY, &off, sizeof off) != 0) || (kind == 1 && setsockopt(file, SOL_SOCKET, SO_REUSEADDR, &on, sizeof on) != 0)
        || (kind == 2 && setsockopt(file, SOL_SOCKET, SO_SNDBUF, &longest, sizeof longest) != 0)) {
        int error = errno;
        close(file);
        return -error;
    }
    return ready_socket(file);
}

int32_t zjar_socket_bind(int32_t file, const struct array *address, int32_t scope, int32_t port) {
    union peer place = socket_place(file, address, scope, port);
    return bind(file, &place.any, place.any.sa_len) == 0 ? 0 : -errno;
}

int32_t zjar_socket_listen(int32_t file, int32_t backlog) {
    return listen(file, backlog) == 0 ? 0 : -errno;
}

// How a connection that takes its time came out.
static int32_t outcome(int32_t file) {
    int error = 0;
    socklen_t size = sizeof error;
    if (getsockopt(file, SOL_SOCKET, SO_ERROR, &error, &size) != 0) return -errno;
    return -error;
}

int32_t zjar_socket_finish(int32_t file) {
    struct pollfd one = { .fd = file, .events = POLLOUT };
    return poll(&one, 1, 0) == 0 ? socket_late : outcome(file);
}

int32_t zjar_socket_connect(int32_t file, const struct array *address, int32_t scope, int32_t port, int32_t millis) {
    union peer place = socket_place(file, address, scope, port);
    uint64_t end = end_of(millis);
    if (connect(file, &place.any, place.any.sa_len) == 0) return 0;
    if (errno != EINPROGRESS && errno != EINTR) return -errno;
    if (millis < 0) return socket_late;
    int32_t result = wait_for(file, POLLOUT, end, false);
    return result < 0 ? result : outcome(file);
}

int32_t zjar_socket_accept(int32_t file, int32_t millis) {
    uint64_t end = end_of(millis);
    for (;;) {
        int one = accept(file, NULL, NULL);
        if (one >= 0) return ready_socket(one);
        if (errno == EMFILE && more_files()) continue;
        if (!must_wait() && errno != ECONNABORTED) return -errno;
        if (millis < 0) return socket_late;
        int32_t result = wait_for(file, POLLIN, end, false);
        if (result < 0) return result;
    }
}

int32_t zjar_socket_read(int32_t file, struct array *bytes, int32_t offset, int32_t count, int32_t millis) {
    uint64_t end = end_of(millis);
    for (;;) {
        ssize_t size = read(file, bytes->elements + offset, (size_t)count);
        if (size >= 0) return (int32_t)size;
        if (!must_wait()) return -errno;
        if (millis < 0) return socket_late;
        int32_t result = wait_for(file, POLLIN, end, false);
        if (result < 0) return result;
    }
}

int32_t zjar_socket_write(int32_t file, const struct array *bytes, int32_t offset, int32_t count) {
    while (count > 0) {
        ssize_t size = send(file, bytes->elements + offset, (size_t)count, 0);
        if (size >= 0) {
            offset += (int32_t)size;
            count -= (int32_t)size;
            continue;
        }
        if (!must_wait()) return -errno;
        int32_t result = wait_for(file, POLLOUT, 0, false);
        if (result < 0) return result;
    }
    return 0;
}

// Without waiting. Returns how many there was room for.
int32_t zjar_socket_put(int32_t file, const struct array *bytes, int32_t offset, int32_t count) {
    ssize_t size = write(file, bytes->elements + offset, (size_t)count);
    return size >= 0 ? (int32_t)size : must_wait() ? socket_late : -errno;
}

int32_t zjar_socket_await(int32_t file, int32_t output, int32_t millis) {
    return wait_for(file, output ? POLLOUT : POLLIN, end_of(millis), true);
}

// In `events` are 1 for what it reads and 2 for what it writes, first what is asked and then what is there.
int32_t zjar_socket_select(const struct array *files, struct array *events, int32_t count, int32_t bell, int32_t millis) {
    struct pollfd *all = malloc(((size_t)count + 1) * sizeof *all);
    if (all == NULL) return -ENOMEM;
    int32_t *wanted = (int32_t *)events->elements;
    for (int32_t i = 0; i < count; i++) {
        all[i] = (struct pollfd){ .fd = ((const int32_t *)files->elements)[i], .events = (short)((wanted[i] & 1 ? POLLIN : 0) | (wanted[i] & 2 ? POLLOUT : 0)) };
    }
    all[count] = (struct pollfd){ .fd = bell, .events = POLLIN };
#ifdef ZJAR_THREADS
    current->events = bell;
#endif
    int found = poll_until(all, (nfds_t)count + 1, millis < 0 ? 1 : end_of(millis));
    int32_t result = found < 0 ? -errno : found;
#ifdef ZJAR_THREADS
    current->events = 0;
#endif
    if (found > 0) {
        const short both = POLLHUP | POLLERR | POLLNVAL;
        for (int32_t i = 0; i < count; i++) wanted[i] &= (all[i].revents & (POLLIN | both) ? 1 : 0) | (all[i].revents & (POLLOUT | both) ? 2 : 0);
        struct kevent rung;
        struct timespec none = { 0 };
        if (all[count].revents != 0) kevent(bell, NULL, 0, &rung, 1, &none);
    }
    free(all);
    return result;
}

int32_t zjar_socket_pipe(struct array *ends) {
    int32_t result = zjar_process_pipe(ends);
    int *both = (int *)ends->elements;
    if (result < 0) return result;
    if ((result = ready_socket(both[0])) < 0) close(both[1]);
    else if ((result = ready_socket(both[1])) < 0) close(both[0]);
    return result < 0 ? result : 0;
}

int32_t zjar_socket_urgent(int32_t file, int32_t data) {
    char one = (char)data;
    while (send(file, &one, 1, MSG_OOB) < 0) {
        if (!must_wait()) return -errno;
        int32_t result = wait_for(file, POLLOUT, 0, false);
        if (result < 0) return result;
    }
    return 0;
}

int32_t zjar_socket_send(int32_t file, const struct array *bytes, int32_t offset, int32_t count, const struct array *address, int32_t scope, int32_t port, int32_t millis) {
    union peer place;
    if (address != NULL) place = socket_place(file, address, scope, port);
    while (sendto(file, bytes->elements + offset, (size_t)count, 0, address == NULL ? NULL : &place.any, address == NULL ? 0 : place.any.sa_len) < 0) {
        if (!must_wait()) return -errno;
        if (millis < 0) return socket_late;
        int32_t result = wait_for(file, POLLOUT, 0, false);
        if (result < 0) return result;
    }
    return 0;
}

static void write_place(union peer from, struct array *found) {
    char *to = found->elements;
    // Even one of the other kind can get those of IPv4, if it is bound to such an address.
    if (from.any.sa_family == AF_INET) {
        struct sockaddr_in four = from.four;
        from.six = (struct sockaddr_in6){ .sin6_port = four.sin_port };
        from.six.sin6_addr.s6_addr[10] = from.six.sin6_addr.s6_addr[11] = 0xFF;
        memcpy(&from.six.sin6_addr.s6_addr[12], &four.sin_addr, 4);
    }
    const struct sockaddr_in6 *place = &from.six;
    int length = IN6_IS_ADDR_V4MAPPED(&place->sin6_addr) ? 4 : 16;
    uint32_t scope = htonl(place->sin6_scope_id), port = htonl(ntohs(place->sin6_port));
    *to++ = (char)length;
    memcpy(to, place->sin6_addr.s6_addr + 16 - length, (size_t)length);
    memcpy(to + length, &scope, 4);
    memcpy(to + length + 4, &port, 4);
}

// What there is no room for is lost.
int32_t zjar_socket_receive(int32_t file, struct array *bytes, int32_t offset, int32_t count, struct array *from, int32_t millis) {
    uint64_t end = millis < 0 ? 0 : end_of(millis);
    // The system leaves the datagram there if there is no room at all.
    char rest;
    bool none = count == 0;
    for (;;) {
        union peer place;
        socklen_t size = sizeof place;
        ssize_t got = recvfrom(file, none ? &rest : bytes->elements + offset, none ? 1 : (size_t)count, 0, &place.any, &size);
        if (got >= 0) {
            write_place(place, from);
            return none ? 0 : (int32_t)got;
        }
        if (!must_wait()) return -errno;
        if (millis < 0) return socket_late;
        int32_t result = wait_for(file, POLLIN, end, false);
        if (result < 0) return result;
    }
}

// With a source, only what comes from there: the system can do that for IPv4 alone.
int32_t zjar_socket_group(int32_t file, const struct array *address, const struct array *source, int32_t number, int32_t join) {
    union peer group = socket_place(file, address, 0, 0);
    bool four = group.any.sa_family == AF_INET;
    int result;
    if (source != NULL) {
        struct group_source_req one = { .gsr_interface = (uint32_t)number };
        union peer from = socket_place(file, source, 0, 0);
        memcpy(&one.gsr_group, &group, group.any.sa_len);
        memcpy(&one.gsr_source, &from, from.any.sa_len);
        result = setsockopt(file, four ? IPPROTO_IP : IPPROTO_IPV6, join ? MCAST_JOIN_SOURCE_GROUP : MCAST_LEAVE_SOURCE_GROUP, &one, sizeof one);
    } else if (four) {
        struct group_req one = { .gr_interface = (uint32_t)number };
        memcpy(&one.gr_group, &group, group.any.sa_len);
        result = setsockopt(file, IPPROTO_IP, join ? MCAST_JOIN_GROUP : MCAST_LEAVE_GROUP, &one, sizeof one);
    } else {
        struct ipv6_mreq one = { group.six.sin6_addr, (unsigned)number };
        result = setsockopt(file, IPPROTO_IPV6, join ? IPV6_JOIN_GROUP : IPV6_LEAVE_GROUP, &one, sizeof one);
    }
    return result == 0 ? 0 : -errno;
}

int32_t zjar_socket_available(int32_t file) {
    int size = 0;
    return ioctl(file, FIONREAD, &size) == 0 ? size : -errno;
}

int32_t zjar_socket_shutdown(int32_t file, int32_t output) {
    return shutdown(file, output ? SHUT_WR : SHUT_RD) == 0 || errno == ENOTCONN ? 0 : -errno;
}

// The first byte says which side: 0 for this one.
int32_t zjar_socket_address(int32_t file, struct array *found) {
    union peer place;
    socklen_t size = sizeof place;
    if ((found->elements[0] == 0 ? getsockname : getpeername)(file, &place.any, &size) != 0) return -errno;
    write_place(place, found);
    return 0;
}

// In the order of Connection.java.
static const struct { int level, name; bool number; } socket_options[] = {
    { SOL_SOCKET, SO_KEEPALIVE }, { SOL_SOCKET, SO_SNDBUF, true }, { SOL_SOCKET, SO_RCVBUF, true }, { SOL_SOCKET, SO_REUSEADDR }, { SOL_SOCKET, SO_REUSEPORT },
    { SOL_SOCKET, SO_LINGER }, { IPPROTO_IPV6, IPV6_TCLASS, true }, { IPPROTO_TCP, TCP_NODELAY }, { SOL_SOCKET, SO_OOBINLINE }, { SOL_SOCKET, SO_BROADCAST },
    { IPPROTO_IPV6, IPV6_MULTICAST_HOPS, true }, { IPPROTO_IPV6, IPV6_MULTICAST_LOOP }, { IPPROTO_IPV6, IPV6_MULTICAST_IF, true }, { IPPROTO_IPV6, IPV6_UNICAST_HOPS, true },
};

// Sets the level to that of IPv4 for a connection of that alone.
static int option_name(int file, int32_t option, int *level) {
    *level = socket_options[option].level;
    int name = socket_options[option].name;
    if (*level != IPPROTO_IPV6 || !is_four(file)) return name;
    *level = IPPROTO_IP;
    return name == IPV6_TCLASS ? IP_TOS : name == IPV6_MULTICAST_HOPS ? IP_MULTICAST_TTL : name == IPV6_MULTICAST_LOOP ? IP_MULTICAST_LOOP : name == IPV6_MULTICAST_IF ? IP_MULTICAST_IFINDEX : IP_TTL;
}

// The time of SO_LINGER is one more than it is, and 0 if there is none.
int32_t zjar_socket_option(int32_t file, int32_t option) {
    int level, name = option_name(file, option, &level), value = 0;
    struct linger linger;
    socklen_t size = name == SO_LINGER ? sizeof linger : sizeof value;
    if (getsockopt(file, level, name, name == SO_LINGER ? (void *)&linger : &value, &size) != 0) return -errno;
    // macOS 15 keeps 16 bits and gives 65535 back as -1.
    if (name == SO_LINGER) return linger.l_onoff ? (linger.l_linger & 0xFFFF) + 1 : 0;
    // The system has its own number for what is on.
    return socket_options[option].number ? value : value != 0;
}

int32_t zjar_socket_set_option(int32_t file, int32_t option, int32_t value) {
    int level, name = option_name(file, option, &level);
    struct linger linger = { value != 0, value - 1 };
    if (value == 0) linger.l_linger = 0;
    int type = 0;
    socklen_t size = sizeof type;
    // As Java does: some room for what comes, no more than there can be, and for datagrams one more option to share a port.
    if (option == 1 || option == 2) {
        int most;
        size_t length = sizeof most;
        if (sysctlbyname("kern.ipc.maxsockbuf", &most, &length, NULL, 0) == 0 && value > most / 5 * 4) value = most / 5 * 4;
        if (option == 2 && value < 1024) value = 1024;
    }
    if (level == SOL_SOCKET && name == SO_REUSEADDR && getsockopt(file, SOL_SOCKET, SO_TYPE, &type, &size) == 0 && type == SOCK_DGRAM) setsockopt(file, SOL_SOCKET, SO_REUSEPORT, &value, sizeof value);
    const void *from = name == SO_LINGER ? (const void *)&linger : &value;
    return setsockopt(file, level, name, from, name == SO_LINGER ? sizeof linger : sizeof value) == 0 ? 0 : -errno;
}

// The system forgets the address on this side with it, and takes no other one. So,
// as in Java, a new one with the same options takes its place. Returns 1 then.
int32_t zjar_socket_disconnect(int32_t file, const struct array *address, int32_t scope, int32_t port) {
    if (disconnectx(file, SAE_ASSOCID_ANY, SAE_CONNID_ANY) != 0) return -errno;
    union peer own = socket_place(file, address, scope, port), now;
    socklen_t size = sizeof now;
    if (getsockname(file, &now.any, &size) != 0) return -errno;
    bool four = own.any.sa_family == AF_INET;
    // The port is in the same place in both.
    if (now.four.sin_port == own.four.sin_port && (four ? now.four.sin_addr.s_addr == own.four.sin_addr.s_addr : memcmp(&now.six.sin6_addr, &own.six.sin6_addr, sizeof own.six.sin6_addr) == 0)) return 0;
    int32_t fresh = zjar_socket_open(2, four);
    if (fresh < 0) return fresh;
    static const int kept[] = { 1, 2, 3, 4, 6, 9, 10, 11, 12 };
    for (size_t i = 0; i < sizeof kept / sizeof *kept; i++) {
        int32_t value = zjar_socket_option(file, kept[i]);
        if (value >= 0 && value != zjar_socket_option(fresh, kept[i])) zjar_socket_set_option(fresh, kept[i], value);
    }
    int32_t result = dup2(fresh, file) < 0 || fcntl(file, F_SETFD, FD_CLOEXEC) != 0 || bind(file, &own.any, own.any.sa_len) != 0 ? -errno : 1;
    close(fresh);
#ifdef ZJAR_THREADS
    for (struct waiter *at = waiters; at != NULL; at = at->next) if (at->file == file) zjar_socket_ring(at->bell);
#endif
    return result;
}

extern char **environ;
struct array *zjar_variable(int32_t at) {
    return text_of(environ[at]);
}

// The processes of ProcessCalls.java.

int32_t zjar_process_pipe(struct array *ends) {
    while (pipe((int *)ends->elements) != 0) {
        if (errno != EMFILE || !more_files()) return -errno;
    }
    return 0;
}

static char **texts_of(const struct array *strings) {
    char **texts = calloc((size_t)strings->length + 1, sizeof *texts);
    if (texts == NULL) out_of_memory();
    for (int32_t i = 0; i < strings->length; i++) texts[i] = path_of(((struct array *const *)strings->elements)[i]);
    return texts;
}

static void free_texts(char **texts) {
    for (char **text = texts; *text != NULL; text++) free(*text);
    free(texts);
}

// `with` begins with room for the shell, which runs a script that does not name
// a program for itself.
static int start_file(pid_t *pid, const char *file, char **with, char **environment, const posix_spawn_file_actions_t *files, const posix_spawnattr_t *how) {
    int error = posix_spawn(pid, file, files, how, with + 1, environment);
    if (error != ENOEXEC) return error;
    char *name = with[1], shell[] = "/bin/sh";
    with[0] = shell;
    with[1] = (char *)file;
    error = posix_spawn(pid, shell, files, how, with, environment);
    with[1] = name;
    return error;
}

// Looks where the PATH of this program says, not that of the new one, as Java does.
static int start_found(pid_t *pid, char **with, char **environment, const posix_spawn_file_actions_t *files, const posix_spawnattr_t *how) {
    const char *name = with[1], *place = getenv("PATH");
    if (*name == 0) return ENOENT;
    if (strchr(name, '/') != NULL) return start_file(pid, name, with, environment, files, how);
    if (place == NULL) place = "/usr/bin:/bin";
    bool forbidden = false;
    while (true) {
        size_t size = strcspn(place, ":");
        char *file;
        if (asprintf(&file, "%.*s%s%s", (int)size, place, size == 0 ? "./" : place[size - 1] == '/' ? "" : "/", name) < 0) out_of_memory();
        int error = start_file(pid, file, with, environment, files, how);
        free(file);
        if (error == EACCES) forbidden = true;
        else if (error != ENOENT && error != ENOTDIR && error != ELOOP && error != ENAMETOOLONG) return error;
        if (place[size] == 0) return forbidden ? EACCES : error;
        place += size + 1;
    }
}

int32_t zjar_process_start(const struct array *command, const struct array *environment, const struct array *directory, int32_t in, int32_t out, int32_t err) {
    posix_spawn_file_actions_t files;
    posix_spawnattr_t how;
    sigset_t signals;
    char **words = texts_of(command), **variables = environment == NULL ? environ : texts_of(environment);
    char **with = calloc((size_t)command->length + 2, sizeof *with);
    if (with == NULL) out_of_memory();
    memcpy(with + 1, words, (size_t)command->length * sizeof *with);
    char *place = directory == NULL ? NULL : path_of(directory);
    posix_spawn_file_actions_init(&files);
    // Copies above 2, since a program that was started without its streams gets
    // files with their numbers. One that is not open stays closed.
    int streams[] = { in, out, err < 0 ? out : err };
    for (int i = 0; i < 3; i++) {
        int file;
        while ((file = fcntl(streams[i], F_DUPFD_CLOEXEC, 3)) < 0 && errno == EMFILE && more_files());
        streams[i] = file;
        if (file >= 0) posix_spawn_file_actions_adddup2(&files, file, i);
    }
    if (place != NULL) posix_spawn_file_actions_addchdir_np(&files, place);
    // This program ignores SIGPIPE, and a new one would do so too.
    sigemptyset(&signals);
    sigaddset(&signals, SIGPIPE);
    posix_spawnattr_init(&how);
    posix_spawnattr_setflags(&how, POSIX_SPAWN_CLOEXEC_DEFAULT | POSIX_SPAWN_SETSIGDEF);
    posix_spawnattr_setsigdefault(&how, &signals);
    // Else the system forgets how a process ended.
    signal(SIGCHLD, SIG_DFL);
    pid_t pid;
    struct thread *self = leave_turn();
    int error = start_found(&pid, with, variables, &files, &how);
    enter_turn(self);
    for (int i = 0; i < 3; i++) if (streams[i] >= 0) close(streams[i]);
    posix_spawn_file_actions_destroy(&files);
    posix_spawnattr_destroy(&how);
    free(place);
    free(with);
    free_texts(words);
    if (environment != NULL) free_texts(variables);
    return error == 0 ? pid : -error;
}

int32_t zjar_process_result(int32_t pid) {
    int status;
    pid_t ended;
    do ended = waitpid(pid, &status, WNOHANG);
    while (ended < 0 && errno == EINTR);
    if (ended == 0) return -1;
    if (ended < 0) return 0;
    return WIFSIGNALED(status) ? 0x80 + WTERMSIG(status) : WEXITSTATUS(status);
}

void zjar_process_await(int32_t pid, int64_t nanos) {
    int events = kqueue();
    if (events < 0) {
        // Too many files are open. The caller asks again.
        struct thread *self = leave_turn();
        usleep(1000);
        enter_turn(self);
        return;
    }
    struct kevent wanted, interrupt, found;
    EV_SET(&wanted, pid, EVFILT_PROC, EV_ADD, NOTE_EXIT, 0, NULL);
    // It is there before another thread can use it.
    EV_SET(&interrupt, 0, EVFILT_USER, EV_ADD, 0, 0, NULL);
    kevent(events, &interrupt, 1, NULL, 0, NULL);
    struct timespec span = { .tv_sec = nanos / 1000000000, .tv_nsec = nanos % 1000000000 };
#ifdef ZJAR_THREADS
    current->events = events;
#endif
    struct thread *self = leave_turn();
    kevent(events, &wanted, 1, &found, 1, nanos < 0 ? NULL : &span);
    enter_turn(self);
#ifdef ZJAR_THREADS
    self->events = 0;
#endif
    close(events);
}

int32_t zjar_process_signal(int32_t pid, int32_t forcibly) {
    return kill(pid, forcibly ? SIGKILL : SIGTERM) == 0;
}

static int64_t start_of(const struct kinfo_proc *process) {
    return (int64_t)process->kp_proc.p_starttime.tv_sec * 1000 + process->kp_proc.p_starttime.tv_usec / 1000;
}

int32_t zjar_process_find(int32_t pid, struct array *into) {
    int name[] = { CTL_KERN, KERN_PROC, KERN_PROC_PID, pid };
    struct kinfo_proc process;
    size_t size = sizeof process;
    if (pid < 0 || sysctl(name, 4, &process, &size, NULL, 0) != 0 || size == 0) return false;
    int64_t *about = (int64_t *)into->elements;
    about[0] = process.kp_eproc.e_ppid;
    about[1] = start_of(&process);
    about[2] = process.kp_eproc.e_ucred.cr_uid;
    return process.kp_proc.p_stat != SZOMB;
}

int32_t zjar_process_everyone(struct array *into) {
    int name[] = { CTL_KERN, KERN_PROC, KERN_PROC_ALL };
    struct kinfo_proc *all = NULL;
    size_t size;
    // There can be more of them by the second call.
    do {
        free(all);
        if (sysctl(name, 3, NULL, &size, NULL, 0) != 0) return 0;
        size += 16 * sizeof *all;
        if ((all = malloc(size)) == NULL) out_of_memory();
    } while (sysctl(name, 3, all, &size, NULL, 0) != 0 && errno == ENOMEM);
    int32_t count = 0;
    for (size_t i = 0; i < size / sizeof *all; i++) {
        if (all[i].kp_proc.p_stat == SZOMB) continue;
        if (count + 3 <= into->length) {
            int64_t *about = (int64_t *)into->elements + count;
            about[0] = all[i].kp_proc.p_pid;
            about[1] = all[i].kp_eproc.e_ppid;
            about[2] = start_of(&all[i]);
        }
        count += 3;
    }
    free(all);
    return count;
}

// The system gives the number of the arguments, the file, zeros, the arguments
// and then the environment.
struct array *zjar_process_command(int32_t pid) {
    int name[] = { CTL_KERN, KERN_ARGMAX }, count;
    size_t size = sizeof count;
    if (sysctl(name, 2, &count, &size, NULL, 0) != 0) return NULL;
    size = (size_t)count;
    char *all = malloc(size);
    if (all == NULL) out_of_memory();
    int which[] = { CTL_KERN, KERN_PROCARGS2, pid };
    if (sysctl(which, 3, all, &size, NULL, 0) != 0 || size <= sizeof count) {
        free(all);
        return NULL;
    }
    memcpy(&count, all, sizeof count);
    const char *end = all + size, *at = all + sizeof count;
    char *kept_to = all;
    size_t length = strnlen(at, (size_t)(end - at));
    memmove(kept_to, at, length);
    at += length;
    kept_to += length;
    *kept_to++ = 0;
    while (at < end && *at == 0) at++;
    // The first argument is the name of the program.
    for (int i = 0; i < count && at < end; i++) {
        length = strnlen(at, (size_t)(end - at));
        if (i > 0) {
            memmove(kept_to, at, length);
            kept_to += length;
            *kept_to++ = 0;
        }
        at += length + 1;
    }
    struct array *text = decode((const unsigned char *)all, (const unsigned char *)kept_to, utf_8);
    free(all);
    return text;
}

struct array *zjar_process_user(int32_t number) {
    const struct passwd *user = getpwuid((uid_t)number);
    return text_of(user == NULL ? NULL : user->pw_name);
}

int32_t zjar_process_own(void) {
    return getpid();
}

int64_t zjar_process_used(void) {
    return (int64_t)clock_gettime_nsec_np(CLOCK_PROCESS_CPUTIME_ID);
}

extern void zjar_entry(void);

int main(int argc, char **argv) {
    argument_count = argc;
    arguments = argv;
    // As in Java, text that nobody reads does not end the program.
    signal(SIGPIPE, SIG_IGN);
    handle_signals();
    // The stack has 16 MB, which the linker of Zig writes into the program,
    // whatever `ulimit -s` says.
    pthread_t self = pthread_self();
    zjar_stack_limit = (uintptr_t)pthread_get_stackaddr_np(self) - pthread_get_stacksize_np(self) + stack_reserve;
#ifdef ZJAR_THREADS
    current->limit = zjar_stack_limit;
#endif
    zjar_entry();
#if defined(ZJAR_REPORT_LEAKS) && defined(ZJAR_THREADS)
    if (end_threads()) report_leaks();
#elif defined(ZJAR_REPORT_LEAKS)
    report_leaks();
#endif
    return 0;
}

#ifdef ZJAR_CHARACTERS
#include "characters.c"
#endif

#ifdef ZJAR_TLS
#include "tls.c"
#endif

#ifdef ZJAR_RESOURCES
// What classpath.zig wrote: the number of names, the names in order, and the
// bytes. All places count from the start.
__asm__(".const\n.p2align 3\n_zjar_resources:\n.incbin \"resources\"\n");
struct resource { int64_t module, name, name_size, bytes, size, kind, callers; };
extern const struct { int64_t count; struct resource all[]; } resources __asm__("_zjar_resources");
enum { stored, deflated, in_directory, directory, in_module_directory };
enum { no_module = 1 };
// The module that calls `Class.getResourceAsStream`.
extern int32_t zjar_caller;

struct resource_stream {
    struct object object;
    struct object *in;
    const struct resource *resource;
    int64_t at, rest, closed;
};

__attribute__((noreturn)) static void no_resource(const struct array *name, const char *what) {
    fflush(stdout);
    fprintf(stderr, "zjar: cannot read the %s \"", what);
    write_units(stderr, units_of(name), (size_t)name->length);
    fputs("\" as a resource\n", stderr);
    exit(70);
}

static const struct resource *resource_of(int32_t module, const unsigned char *text, size_t size) {
    int64_t from = 0, to = resources.count;
    while (from < to) {
        int64_t middle = (from + to) / 2;
        const struct resource *it = &resources.all[middle];
        size_t its_size = (size_t)it->name_size;
        int64_t order = it->module - module;
        if (order == 0) order = memcmp((const char *)&resources + it->name, text, its_size < size ? its_size : size);
        if (order == 0) order = it->name_size - (int64_t)size;
        if (order == 0) return it;
        if (order < 0) from = middle + 1;
        else to = middle;
    }
    return NULL;
}

// Null if there is none. Stops the program where Java finds something that is
// not here: a class file, which can be one of its own library, the list of the
// files in a directory, and names that only the file system understands.
const struct resource *zjar_find_resource(const struct array *name, int32_t module) {
    const uint16_t *units = units_of(name);
    unsigned char *text = malloc((size_t)name->length * 3 + 1);
    if (text == NULL) out_of_memory();
    size_t size = 0;
    for (int32_t i = 0; i < name->length; i++) {
        // Java throws an exception for these, but only for a file in a JAR.
        if (units[i] >= 0xD800 && units[i] < 0xE000 && module != 0) no_resource(name, "unusual name");
        size += (size_t)put_utf_8(text + size, units[i]);
    }
    if (size >= 6 && memcmp(text + size - 6, ".class", 6) == 0) no_resource(name, "class file");
    // From here Java looks into the modules too.
    if (module == no_module && zjar_package_count > 0) no_resource(name, "file outside of the modules");
    const struct resource *found = resource_of(module, text, size);
    if (found != NULL && found->callers != 0 && ((const char *)&resources)[found->callers + zjar_caller] == 0) {
        free(text);
        return NULL;
    }
    if (found != NULL && found->kind == directory) no_resource(name, "directory");
    if (found != NULL && found->kind == in_module_directory) no_resource(name, "file of a module in a directory");
    // A program with files from a directory has the empty name of the directory
    // itself.
    // Java does not leave it, so it has nothing with a slash in front.
    int outside = module == no_module && size > 0 && text[0] == '/';
    if (found == NULL && !outside && resource_of(module, text, 0) != NULL) {
        size_t begin = 0;
        for (size_t end = 0; end <= size; end++) {
            if (end < size && text[end] != '/') continue;
            size_t part = end - begin;
            if (part == 0 || (part <= 2 && text[begin] == '.' && text[end - 1] == '.')) no_resource(name, "unusual name");
            begin = end + 1;
        }
    }
    free(text);
    return found;
}

int64_t zjar_resource_size(const struct resource *resource) {
    return resource->size;
}

// 0 for a file of a JAR on the class path, and in a module 1 if it is stored
// and 2 if not. Others are in a directory.
// The others on the class path with the same name have a 0 and their number after
// it. They are only there if the program asks for them, and those of Java never.
const struct resource *zjar_next_resource(const struct array *name, int32_t module, int32_t before) {
    if (module != no_module) return NULL;
    char *path = path_of(name), *text = NULL;
    int size = asprintf(&text, "%s%c%d", path, 0, before);
    free(path);
    if (size < 0) out_of_memory();
    const struct resource *found = resource_of(module, (const unsigned char *)text, (size_t)size);
    free(text);
    if (found != NULL && found->kind == directory) no_resource(name, "directory");
    return found;
}

int32_t zjar_resource_is_file(const struct resource *resource) {
    return resource->kind == in_directory;
}

int32_t zjar_resource_kind(const struct resource *resource) {
    if (resource->kind == in_directory) return 3;
    return resource->module == no_module ? 0 : resource->kind == stored ? 1 : 2;
}

static void take_resource(struct resource_stream *stream, int64_t count) {
    stream->at += count;
    stream->rest -= count;
    if (stream->rest == 0 && stream->resource->kind == stored) stream->closed = 1;
}

// The number of bytes, -1 at the end, -2 if the stream is closed, -3 if there
// is no array, -4 if the array has no such part. The order in which Java looks
// at these depends on whether the JAR has the entry compressed.
int32_t zjar_read_resource(struct resource_stream *stream, struct array *bytes, int32_t offset, int32_t count) {
    int64_t rest = stream->rest;
    if (stream->resource->kind == stored) {
        if (rest == 0) return -1;
        if (count > rest) count = (int32_t)rest;
        if (count <= 0) return 0;
    } else if (stream->closed) return -2;
    if (bytes == NULL) return -3;
    if (offset < 0 || count < 0 || count > bytes->length - offset) return -4;
    if (count == 0) return 0;
    // A file in a directory can have been skipped beyond its end.
    if (rest <= 0) return -1;
    if (count > rest) count = (int32_t)rest;
    memcpy(bytes->elements + offset, (const char *)&resources + stream->resource->bytes + stream->at, (size_t)count);
    take_resource(stream, count);
    return count;
}

// 0 if `skip` can go on, else 1 for a closed stream, 2 for a negative count and
// 3 for an error of the system, which `zjar_error_text` has.
int32_t zjar_resource_problem(const struct resource_stream *stream, int64_t count) {
    int64_t to;
    if (stream->resource->kind == in_directory) {
        // The buffer around it asks for nothing negative.
        if (!__builtin_add_overflow(stream->at, count, &to)) return 0;
        errno = EOVERFLOW;
        return 3;
    }
    if (stream->resource->kind != deflated) return 0;
    return count < 0 ? 2 : stream->closed != 0;
}

int64_t zjar_skip_resource(struct resource_stream *stream, int64_t count) {
    int64_t rest = stream->rest;
    switch (stream->resource->kind) {
    case deflated:
        if (count > rest) count = rest;
        break;
    case stored:
        // Java goes back too, and then a closed stream has bytes again.
        if (count > 0 ? count > rest : count < -stream->at) count = count > 0 ? rest : -stream->at;
        break;
    }
    take_resource(stream, count);
    return count;
}

int32_t zjar_resource_available(const struct resource_stream *stream) {
    // zjar takes no file that is too long for this.
    return stream->rest < 0 ? 0 : (int32_t)stream->rest;
}

void zjar_close_resource(struct resource_stream *stream) {
    if (!stream->closed) stream->rest = 0;
    stream->closed = 1;
}
#endif

// What java.util.Formatter does with a format and with numbers. The calls to
// what it writes to and to the arguments are in formatter.zig.

// The parts of a format, six numbers for each. A text of the format has the
// conversion 0, and its start and end. An error has one below 0.
enum part { conversion, argument, part_width, part_precision, part_flags, given_index, part_size };
enum { part_start = argument, part_end = part_width };
// In place of the number of an argument.
enum { no_argument = -2, missing_argument = -1 };
// Those that a format can have, in the order of Java's texts, an upper-case
// conversion, and `%t`.
static const char flag_characters[] = "-#+ 0,(<";
enum { left = 1, alternate = 2, plus = 4, space = 8, zeros = 16, group = 32, parentheses = 64, previous = 128, upper = 256, date = 512 };
// formatter.zig throws an exception for each, with what `argument` has: a
// number or a conversion.
enum wrong { unknown_conversion = 1, illegal_flags, duplicate_flags, illegal_precision, illegal_width, missing_width, mismatch, illegal_index, no_such_argument, illegal_conversion, illegal_character };

static struct array *wrong(const struct array *like, enum wrong wrong, int32_t what, const int32_t part[part_size], int32_t of_flags) {
    struct array *parts = zjar_new_array(like->object.type, part_size);
    int32_t *put = (int32_t *)parts->elements;
    memcpy(put, part, part_size * sizeof *put);
    put[conversion] = -(int32_t)wrong;
    put[argument] = what;
    put[part_flags] = of_flags;
    return parts;
}

// Reads digits. INT32_MIN if the number is too large.
static int32_t number_at(const uint16_t *format, int32_t *at, int32_t end) {
    int64_t v = 0;
    for (; *at < end && is_ascii_digit(format[*at]); ++*at) {
        if (v <= INT32_MAX) v = 10 * v + format[*at] - '0';
    }
    return v <= INT32_MAX ? (int32_t)v : INT32_MIN;
}

static bool is_ascii_letter(uint16_t unit) {
    return (unit | 0x20) >= 'a' && (unit | 0x20) <= 'z';
}

// The first of these flags that the part has, or 0.
static int32_t first_flag(const int32_t part[part_size], const char *flags) {
    for (; *flags != 0; flags++) {
        int32_t flag = 1 << (strchr(flag_characters, *flags) - flag_characters);
        if ((part[part_flags] & flag) != 0) return flag;
    }
    return 0;
}

// What is wrong with a part that has a conversion, or null.
static struct array *check_part(const int32_t part[part_size], const struct array *like) {
    int32_t c = part[conversion], flags = part[part_flags];
    bool no_width = part[part_width] == -1, no_precision = part[part_precision] == -1;
    const char *bad = "";
    if ((flags & date) != 0) {
        if (!no_precision) return wrong(like, illegal_precision, part[part_precision], part, flags);
        if (strchr("HIklMSLNpzZsQBbhAaCYyjmdeRTrDFc", c) == NULL) return wrong(like, unknown_conversion, 't' << 16 | c, part, flags);
        bad = "#+ 0,(";
    } else if (strchr("bsh", c) != NULL) {
        if (c != 's' && (flags & alternate) != 0) return wrong(like, mismatch, c, part, alternate);
        if (no_width && (flags & left) != 0) return wrong(like, missing_width, c, part, flags);
        bad = "+ 0,(";
    } else if (c == 'c') {
        if (!no_precision) return wrong(like, illegal_precision, part[part_precision], part, flags);
        bad = "#+ 0,(";
    } else if (strchr("doxefga", c) != NULL) {
        if (no_width && (flags & (left | zeros)) != 0) return wrong(like, missing_width, c, part, flags);
        if ((flags & plus) != 0 && (flags & space) != 0) return wrong(like, illegal_flags, c, part, flags);
        if ((flags & left) != 0 && (flags & zeros) != 0) return wrong(like, illegal_flags, c, part, flags);
        if (strchr("dox", c) != NULL && !no_precision) return wrong(like, illegal_precision, part[part_precision], part, flags);
        bad = c == 'd' || c == 'g' ? "#" : c == 'a' ? "(," : c == 'f' ? "" : ",";
    } else if (c == '%') {
        if (!no_precision) return wrong(like, illegal_precision, part[part_precision], part, flags);
        if ((flags & 0xFF & ~left) != 0) return wrong(like, illegal_flags, c, part, flags);
    } else if (c == 'n') {
        if (!no_precision) return wrong(like, illegal_precision, part[part_precision], part, flags);
        if (!no_width) return wrong(like, illegal_width, part[part_width], part, flags);
        if ((flags & 0xFF) != 0) return wrong(like, illegal_flags, c, part, flags);
    } else {
        return wrong(like, unknown_conversion, c, part, flags);
    }
    int32_t flag = first_flag(part, bad);
    if (flag != 0) return wrong(like, mismatch, c, part, flag);
    if (no_width && (flags & left) != 0) return wrong(like, missing_width, c, part, flags);
    return NULL;
}

// The parts of a format, or only what is wrong with it. `like` is an `int[]`.
struct array *zjar_parse_format(const struct array *string, const struct array *like) {
    const uint16_t *format = units_of(string);
    int32_t end = string->length, at = 0, next = 0, last = -1;
    int32_t *parts = NULL;
    size_t count = 0, room = 0;
    struct array *failure = NULL;
    while (at < end && failure == NULL) {
        if (count == room) {
            room = 2 * room + 4;
            parts = realloc(parts, room * part_size * sizeof *parts);
            if (parts == NULL) out_of_memory();
        }
        int32_t *part = parts + part_size * count++;
        memset(part, 0, part_size * sizeof *part);
        if (format[at] != '%') {
            part[part_start] = at;
            while (at < end && format[at] != '%') at++;
            part[part_end] = at;
            continue;
        }
        int32_t start = ++at;
        part[part_width] = part[part_precision] = -1;
        // The digits are a width if there is no `$` after them. A 0 before a
        // width is a flag.
        bool has_index = false;
        int32_t index = number_at(format, &at, end);
        if (at > start && at < end && format[at] == '$') {
            has_index = true;
            at++;
        } else {
            at = start;
        }
        int32_t twice = 0;
        for (const char *flag; at < end && format[at] != 0 && format[at] < 0x80 && (flag = strchr(flag_characters, format[at])) != NULL; at++) {
            int32_t bit = 1 << (flag - flag_characters);
            if (twice == 0) twice = part[part_flags] & bit;
            part[part_flags] |= bit;
        }
        if (at < end && is_ascii_digit(format[at])) part[part_width] = number_at(format, &at, end);
        bool is_whole = true;
        if (at < end && format[at] == '.') {
            int32_t from = ++at;
            part[part_precision] = number_at(format, &at, end);
            is_whole = at > from;
        }
        if (at + 1 < end && (format[at] | 0x20) == 't' && (is_ascii_letter(format[at + 1]) || format[at + 1] == '%')) {
            part[part_flags] |= date | (format[at] == 'T' ? upper : 0);
            at++;
        }
        if (!is_whole || at >= end || (!is_ascii_letter(format[at]) && format[at] != '%')) {
            failure = wrong(like, unknown_conversion, start < end ? format[start] : '%', part, 0);
            break;
        }
        uint16_t c = format[at++];
        if (has_index && index <= 0) {
            failure = wrong(like, illegal_index, index, part, 0);
        } else if (twice != 0) {
            failure = wrong(like, duplicate_flags, 0, part, twice);
        } else if (part[part_width] == INT32_MIN) {
            failure = wrong(like, illegal_width, INT32_MIN, part, 0);
        } else if (part[part_precision] == INT32_MIN) {
            failure = wrong(like, illegal_precision, INT32_MIN, part, 0);
        } else {
            part[conversion] = c;
            // Only these have an upper-case form.
            if ((part[part_flags] & date) == 0 && strchr("BHSCXEGA", c) != NULL) {
                part[conversion] = c | 0x20;
                part[part_flags] |= upper;
            }
            bool is_previous = (part[part_flags] & previous) != 0;
            bool takes_none = (c == '%' || c == 'n') && (part[part_flags] & date) == 0;
            if (has_index && !is_previous && !takes_none) part[given_index] = index;
            if (takes_none) part[argument] = no_argument;
            else if (is_previous) part[argument] = last;
            else last = part[argument] = has_index ? index - 1 : next++;
            failure = check_part(part, like);
        }
    }
    if (failure == NULL) {
        if (count > INT32_MAX / part_size) out_of_memory();
        failure = zjar_new_array(like->object.type, (int32_t)count * part_size);
        if (count != 0) memcpy(failure->elements, parts, count * part_size * sizeof *parts);
    }
    free(parts);
    return failure;
}

// What the message of an exception shows of a part.
struct array *zjar_part_text(const struct array *parts, int32_t at) {
    const int32_t *part = (const int32_t *)parts->elements + at;
    struct text text = {0};
    int32_t kind = -part[conversion], what = kind > 0 ? part[argument] : part[conversion];
    if (kind == unknown_conversion) {
        if (what >> 16 != 0) put_text(&text, "t");
        uint16_t unit = (uint16_t)what;
        put(&text, &unit, 1);
        return string_of(&text);
    }
    bool all = kind == missing_width || kind <= 0;
    if (all) put_text(&text, "%");
    for (int i = 0; flag_characters[i] != 0; i++) {
        // Java shows an upper-case conversion as a flag too, only here.
        if (i == 1 && kind == illegal_flags && (part[part_flags] & upper) != 0) put_text(&text, "^");
        if ((part[part_flags] & 1 << i) != 0) put_text(&text, (char[]){flag_characters[i], 0});
    }
    if (all) {
        if (part[given_index] > 0) {
            put_long(&text, part[given_index]);
            put_text(&text, "$");
        }
        if (part[part_width] != -1) put_long(&text, part[part_width]);
        if (part[part_precision] != -1) {
            put_text(&text, ".");
            put_long(&text, part[part_precision]);
        }
        bool is_upper = (part[part_flags] & upper) != 0;
        if ((part[part_flags] & date) != 0) put_text(&text, is_upper ? "T" : "t");
        if (is_upper) what &= ~0x20;
        put_text(&text, (char[]){(char)what, 0});
    }
    return string_of(&text);
}

// The first letter of the class if the object is a box of a number or a
// character, or 0.
static char boxed(const struct object *object) {
    static const char *const names[] = {"Byte", "Short", "Integer", "Long", "Float", "Double", "Character"};
    const char *name = object->type->name;
    size_t before = strlen("java/lang/");
    if (strncmp(name, "java/lang/", before) != 0) return 0;
    for (size_t i = 0; i < sizeof names / sizeof *names; i++) {
        if (strcmp(name + before, names[i]) == 0) return names[i][0];
    }
    return 0;
}

static int64_t whole_in(const struct object *box) {
    const void *value = box + 1;
    switch (boxed(box)) {
        case 'B': return *(const int8_t *)value;
        case 'S': return *(const int16_t *)value;
        case 'C': return *(const uint16_t *)value;
        case 'I': return *(const int32_t *)value;
        default: return *(const int64_t *)value;
    }
}

// Whether it is a BigInteger or a BigDecimal, or of a subclass: 'I' or 'D', or 0.
static char big_kind(const struct object *object) {
    for (const struct type *type = object->type; type != NULL; type = type->super) {
        if (strcmp(type->name, "java/math/BigInteger") == 0) return 'I';
        if (strcmp(type->name, "java/math/BigDecimal") == 0) return 'D';
    }
    return 0;
}

int32_t zjar_is_big(const struct object *object) {
    return big_kind(object) != 0;
}

// What is wrong with the argument for a part, or null. It is not null, and the
// part is not for all objects.
struct array *zjar_check_argument(const struct array *parts, int32_t at, const struct object *object, const struct array *like) {
    const int32_t *part = (const int32_t *)parts->elements + at;
    int32_t c = part[conversion];
    char kind = boxed(object);
    if ((part[part_flags] & date) != 0) return wrong(like, illegal_conversion, c, part, 0);
    if (big_kind(object) != 0 && strchr(big_kind(object) == 'I' ? "dox" : "efg", c) != NULL) return NULL;
    const char *fits = c == 'c' ? "CBSI" : strchr("dox", c) != NULL ? "BSIL" : "FD";
    if (kind == 0 || strchr(fits, kind) == NULL) return wrong(like, illegal_conversion, c, part, 0);
    if (c == 'c') {
        int64_t v = whole_in(object);
        return v < 0 || v > 0x10FFFF ? wrong(like, illegal_character, (int32_t)v, part, 0) : NULL;
    }
    int32_t flag = c == 'o' || c == 'x' ? first_flag(part, "( +") : 0;
    return flag != 0 ? wrong(like, mismatch, c, part, flag) : NULL;
}

// Java goes on here. This would give something else.
__attribute__((noreturn)) void zjar_not_supported(const struct array *what) {
    fflush(stdout);
    fputs("zjar: not supported: ", stderr);
    write_units(stderr, units_of(what), (size_t)what->length);
    fputc('\n', stderr);
    exit(70);
}

// In place of the text of a date, if no text of the program is a format for one.
struct array *zjar_no_date(int32_t conversion, const struct object *time, const struct object *locale) {
    (void)time, (void)locale;
    fflush(stdout);
    fprintf(stderr, "zjar: a format has %%t%c, but no text in the classes of the program has `%%t`\n", (char)conversion);
    exit(70);
}

// In place of looking for the name of a character (library/java/util/regex/Compiler.java).
int32_t zjar_no_names(const struct array *name) {
    (void)name;
    return -2;
}

static void put_many(struct text *text, char character, int64_t count) {
    uint16_t unit = (uint16_t)character;
    while (count-- > 0) put(text, &unit, 1);
}

// Puts digits, a dot after the first `whole` if there are more, and zeros before
// them up to the width, which counts all of the text.
static void put_digits(struct text *text, const char *digits, int64_t count, int64_t whole, int32_t flags, int64_t width) {
    bool is_grouped = (flags & group) != 0;
    int64_t size = count + (count > whole) + (is_grouped ? (whole - 1) / 3 : 0);
    if ((flags & zeros) != 0) put_many(text, '0', width - (int64_t)text->length - size);
    for (int64_t i = 0; i < count; i++) {
        if (i == whole) put_text(text, ".");
        else if (is_grouped && i > 0 && i < whole && (whole - i) % 3 == 0) put_text(text, ",");
        put_many(text, digits[i], 1);
    }
}

// As `struct decimal`, for any number.
struct digits {
    char *digits;
    int64_t count, exponent;
};

// Rounds to this many digits, a half upwards. It can be less than one.
static void rounded(struct digits *d, int64_t count) {
    if (count >= d->count) return;
    bool up = count >= 0 && d->digits[count] >= '5';
    d->count = count > 0 ? count : 0;
    if (!up) {
        if (d->count == 0) {
            d->digits[d->count++] = '0';
            d->exponent = 0;
        }
        return;
    }
    while (d->count > 0 && d->digits[d->count - 1] == '9') d->count--;
    if (d->count > 0) {
        d->digits[d->count - 1]++;
    } else {
        d->digits[d->count++] = '1';
        d->exponent++;
    }
}

// The magnitude with this many digits after the dot.
static void put_fixed(struct text *text, const struct digits *d, int64_t places, int32_t flags, int64_t width) {
    int64_t whole = d->exponent < 0 ? 1 : d->exponent + 1, count = whole + places;
    char *digits = malloc((size_t)count);
    if (digits == NULL) out_of_memory();
    memset(digits, '0', (size_t)count);
    int64_t before = d->exponent < 0 ? -d->exponent : 0;
    for (int64_t i = 0; i < d->count && before + i < count; i++) digits[before + i] = d->digits[i];
    put_digits(text, digits, count, whole, flags, width);
    free(digits);
}

static void put_scientific(struct text *text, struct digits *d, int64_t places, int32_t flags, int64_t width) {
    char exponent[24];
    snprintf(exponent, sizeof exponent, "e%c%02lld", d->exponent < 0 ? '-' : '+', llabs(d->exponent));
    int dot = places == 0 && (flags & alternate) != 0;
    d->exponent = 0;
    put_fixed(text, d, places, flags, width - (int64_t)strlen(exponent) - dot);
    if (dot) put_text(text, ".");
    put_text(text, exponent);
}

// As `Double.toHexString`, with this many digits after the dot.
static void put_hex(struct text *text, double v, int32_t precision, int32_t flags, int64_t width) {
    int exponent;
    double significand = 2 * frexp(v, &exponent);
    exponent--;
    int places = 13;
    bool is_rounded = precision != -1 && precision < places;
    if (is_rounded) places = precision == 0 ? 1 : precision;
    if (v == 0) {
        significand = exponent = 0;
    } else if (is_rounded) {
        // To the even one of two that are as near.
        significand = rint(ldexp(significand, 4 * places));
        significand = ldexp(significand, -4 * places);
        if (significand == 2) {
            significand = 1;
            exponent++;
        }
    } else if (exponent < -1022) {
        significand = ldexp(significand, exponent + 1022);
        exponent = -1022;
    }
    uint64_t fraction = (uint64_t)ldexp(significand - (significand >= 1), 52);
    char digits[14], after[8];
    snprintf(digits, sizeof digits, "%013llx", (unsigned long long)fraction);
    int count = 13;
    while (count > 1 && digits[count - 1] == '0') count--;
    snprintf(after, sizeof after, "p%d", exponent);
    put_text(text, "0x");
    // Java does not count the zeros that the precision adds.
    if ((flags & zeros) != 0) put_many(text, '0', width - (int64_t)text->length - 2 - count - (int64_t)strlen(after));
    put_text(text, significand >= 1 ? "1." : "0.");
    for (int i = 0; i < count; i++) put_many(text, digits[i], 1);
    if (precision > count) put_many(text, '0', (int64_t)precision - count);
    put_text(text, after);
}

// For `%f`, `%e` and `%g`.
static void put_decimal(struct text *text, struct digits d, const int32_t part[part_size], int64_t width) {
    int32_t c = part[conversion], flags = part[part_flags];
    int64_t places = part[part_precision] == -1 ? 6 : part[part_precision];
    bool is_zero = d.digits[0] == '0';
    if (c == 'g') {
        // `places` is the count of all digits here.
        if (places == 0) places = 1;
        rounded(&d, places);
        // A zero of a BigDecimal has an exponent too.
        bool is_fixed = is_zero ? d.exponent == 0 : d.exponent >= -4 && d.exponent < places;
        c = is_fixed ? 'f' : 'e';
        places -= 1 + (is_fixed ? d.exponent : 0);
    }
    if (c == 'f') {
        if (is_zero) d.exponent = 0;
        rounded(&d, d.exponent + 1 + places);
        int64_t dot = part[conversion] == 'f' && places == 0 && (flags & alternate) != 0;
        put_fixed(text, &d, places, flags, width - dot);
        if (dot != 0) put_text(text, ".");
    } else {
        rounded(&d, places + 1);
        put_scientific(text, &d, places, flags, width);
    }
}

static void put_floating(struct text *text, double v, const int32_t part[part_size], int64_t width) {
    if (part[conversion] == 'a') {
        put_hex(text, v, part[part_precision], part[part_flags], width);
        return;
    }
    uint64_t bits;
    memcpy(&bits, &v, sizeof bits);
    int biased = (int)(bits >> 52);
    uint64_t fraction = bits & ((UINT64_C(1) << 52) - 1);
    struct decimal d = {.digits = "0", .count = 1};
    if (v != 0) d = biased == 0 ? decimal_of(fraction, -1074, 53, true) : decimal_of(fraction | UINT64_C(1) << 52, biased - 1075, 53, true);
    put_decimal(text, (struct digits){d.digits, d.count, d.exponent}, part, width);
}

// The sign, and true if a parenthesis must follow the number.
static bool put_sign(struct text *text, bool negative, int32_t flags) {
    bool enclosed = negative && (flags & parentheses) != 0;
    if (enclosed) put_text(text, "(");
    else if (negative) put_text(text, "-");
    else put_text(text, (flags & plus) != 0 ? "+" : (flags & space) != 0 ? " " : "");
    return enclosed;
}

static struct array *finished(struct text *text, int32_t flags) {
    if ((flags & upper) != 0) {
        for (size_t i = 0; i < text->length; i++) {
            if (text->units[i] >= 'a' && text->units[i] <= 'z') text->units[i] -= 0x20;
        }
    }
    return string_of(text);
}

// Writes the digits of a whole number anew, `bits` bits for each: 3 or 4. There
// is room for one more for each that there was.
static int64_t in_bits(char *digits, int64_t count, int bits) {
    uint32_t *words = calloc((size_t)count / 9 + 2, sizeof *words);
    char *out = malloc((size_t)count * 2 + 32);
    if (words == NULL || out == NULL) out_of_memory();
    int64_t size = 0;
    for (int64_t i = 0; i < count;) {
        uint64_t scale = 1, carry = 0;
        for (int k = 0; k < 9 && i < count; k++, i++) {
            carry = 10 * carry + (uint64_t)(digits[i] - '0');
            scale *= 10;
        }
        for (int64_t k = 0; k < size; k++) {
            carry += words[k] * scale;
            words[k] = (uint32_t)carry;
            carry >>= 32;
        }
        if (carry != 0) words[size++] = (uint32_t)carry;
    }
    int64_t made = (32 * size + bits - 1) / bits, first = 0;
    for (int64_t i = 0; i < made; i++) {
        int64_t at = bits * (made - 1 - i), word = at / 32;
        uint64_t two = words[word] | (word + 1 < size ? (uint64_t)words[word + 1] << 32 : 0);
        out[i] = "0123456789abcdef"[two >> at % 32 & ((1u << bits) - 1)];
    }
    while (first < made - 1 && out[first] == '0') first++;
    if (made == 0) out[made++] = '0';
    memcpy(digits, out + first, (size_t)(made - first));
    free(words);
    free(out);
    return made - first;
}

// The same as `zjar_format_number` for what `toString` of a BigInteger or a
// BigDecimal returns.
struct array *zjar_format_big(const struct array *parts, int32_t at, const struct array *string) {
    const int32_t *part = (const int32_t *)parts->elements + at;
    int32_t c = part[conversion], flags = part[part_flags];
    int64_t width = part[part_width];
    const uint16_t *units = units_of(string);
    struct text text = {0};
    struct digits d = {.digits = malloc(2 * (size_t)string->length + 2)};
    if (d.digits == NULL) out_of_memory();
    int64_t point = -1, exponent = 0;
    for (int32_t i = 0; i < string->length; i++) {
        if (units[i] == '.') {
            point = d.count;
        } else if (units[i] == 'E') {
            bool below = units[++i] == '-';
            while (++i < string->length) exponent = 10 * exponent + units[i] - '0';
            if (below) exponent = -exponent;
        } else if (is_ascii_digit(units[i])) {
            d.digits[d.count++] = (char)units[i];
        }
    }
    bool enclosed = put_sign(&text, string->length > 0 && units[0] == '-', flags);
    width -= enclosed;
    if (strchr("dox", c) != NULL) {
        if (c != 'd') d.count = in_bits(d.digits, d.count, c == 'x' ? 4 : 3);
        if ((flags & alternate) != 0 && c != 'd') put_text(&text, c == 'x' ? "0x" : "0");
        put_digits(&text, d.digits, d.count, d.count, flags, width);
    } else {
        d.exponent = exponent + (point < 0 ? d.count : point) - 1;
        int64_t first = 0;
        while (first < d.count - 1 && d.digits[first] == '0') first++;
        memmove(d.digits, d.digits + first, (size_t)(d.count - first));
        d.count -= first;
        d.exponent -= first;
        put_decimal(&text, d, part, width);
    }
    if (enclosed) put_text(&text, ")");
    free(d.digits);
    return finished(&text, flags);
}

// The number or character for a part, without the spaces up to the width.
struct array *zjar_format_number(const struct array *parts, int32_t at, const struct object *object) {
    const int32_t *part = (const int32_t *)parts->elements + at;
    int32_t c = part[conversion], flags = part[part_flags];
    int64_t width = part[part_width];
    struct text text = {0};
    if (c == 'c') {
        uint16_t units[2];
        put(&text, units, (size_t)units_for((int32_t)whole_in(object), units));
        return string_of(&text);
    }
    char kind = boxed(object);
    char digits[32];
    if (c == 'o' || c == 'x') {
        int64_t v = whole_in(object);
        uint64_t bits = kind == 'B' ? (uint8_t)v : kind == 'S' ? (uint16_t)v : kind == 'I' ? (uint32_t)v : (uint64_t)v;
        if ((flags & alternate) != 0) put_text(&text, c == 'x' ? "0x" : "0");
        int count = snprintf(digits, sizeof digits, c == 'x' ? "%llx" : "%llo", (unsigned long long)bits);
        put_digits(&text, digits, count, count, flags, width);
    } else {
        double v = kind == 'F' ? *(const float *)(object + 1) : kind == 'D' ? *(const double *)(object + 1) : 0;
        bool negative = c == 'd' ? whole_in(object) < 0 : signbit(v) != 0 && !isnan(v);
        bool enclosed = !isnan(v) && put_sign(&text, negative, flags);
        width -= enclosed;
        if (c == 'd') {
            int64_t whole = whole_in(object);
            int count = snprintf(digits, sizeof digits, "%llu", (unsigned long long)(negative ? -(uint64_t)whole : (uint64_t)whole));
            put_digits(&text, digits, count, count, flags, width);
        } else if (isnan(v) || isinf(v)) {
            put_text(&text, isnan(v) ? "NaN" : "Infinity");
        } else {
            put_floating(&text, fabs(v), part, width);
        }
        if (enclosed) put_text(&text, ")");
    }
    return finished(&text, flags);
}
