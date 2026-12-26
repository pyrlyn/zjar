// C code that link.zig compiles into every executable: `main`, the println
// methods, uncaught exceptions, and the arrays.

#include <stdarg.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

void zjar_println_int(int32_t v) {
    printf("%d\n", (int)v);
    fflush(stdout);
}

void zjar_println_long(int64_t v) {
    printf("%lld\n", (long long)v);
    fflush(stdout);
}

// println(double) and println(float) print what Double.toString and
// Float.toString of Java 17 return. That is not always the shortest decimal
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
static void fractional(struct decimal *d, uint64_t odd, int twos, int half_twos) {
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
        if (d->count == 1 && (d->exponent < -3 || d->exponent >= 8)) low = high = false;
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

// Prints a value whose magnitude is fraction * 2^exponent. `precision` is
// the number of bits in the significand of the type.
static void println_finite(bool negative, uint64_t fraction, int exponent, int precision) {
    const char *sign = negative ? "-" : "";
    if (fraction == 0) {
        printf("%s0.0\n", sign);
        return;
    }
    int zeros = __builtin_ctzll(fraction);
    int bits = 64 - __builtin_clzll(fraction) + exponent;
    struct decimal d;
    if (exponent + zeros >= 0 && bits <= 63) {
        whole(&d, fraction >> zeros << (exponent + zeros), bits - precision - 2);
    } else {
        // Half the distance to a neighbour. Below a power of two that one is
        // half as far away, and Java 17 uses its distance on both sides.
        bool power_of_two = fraction >> zeros == 1;
        fractional(&d, fraction >> zeros, exponent + zeros, exponent - 1 - power_of_two);
    }
    if (d.exponent >= 7 || d.exponent < -3) {
        printf("%s%c.%.*sE%d\n", sign, d.digits[0], d.count > 1 ? d.count - 1 : 1,
               d.count > 1 ? d.digits + 1 : "0", d.exponent);
    } else if (d.exponent < 0) {
        printf("%s0.%.*s%.*s\n", sign, -d.exponent - 1, "00", d.count, d.digits);
    } else {
        int before = d.exponent + 1;
        while (d.count <= before) d.digits[d.count++] = '0';
        printf("%s%.*s.%.*s\n", sign, before, d.digits, d.count - before, d.digits + before);
    }
}

void zjar_println_double(double v) {
    uint64_t bits;
    memcpy(&bits, &v, sizeof bits);
    int biased = (int)(bits >> 52) & 0x7ff;
    uint64_t fraction = bits & ((UINT64_C(1) << 52) - 1);
    bool negative = bits >> 63 != 0;
    if (biased == 0x7ff) {
        puts(fraction != 0 ? "NaN" : negative ? "-Infinity" : "Infinity");
    } else if (biased == 0) {
        println_finite(negative, fraction, -1074, 53);
    } else {
        println_finite(negative, fraction | UINT64_C(1) << 52, biased - 1075, 53);
    }
    fflush(stdout);
}

void zjar_println_float(float v) {
    uint32_t bits;
    memcpy(&bits, &v, sizeof bits);
    int biased = (int)(bits >> 23) & 0xff;
    uint32_t fraction = bits & ((UINT32_C(1) << 23) - 1);
    bool negative = bits >> 31 != 0;
    if (biased == 0xff) {
        puts(fraction != 0 ? "NaN" : negative ? "-Infinity" : "Infinity");
    } else if (biased == 0) {
        println_finite(negative, fraction, -149, 24);
    } else {
        println_finite(negative, fraction | UINT32_C(1) << 23, biased - 150, 24);
    }
    fflush(stdout);
}

// How many static initializers are running.
int32_t zjar_initializing;

// Starts what `java -jar` prints for an uncaught exception, without the stack
// traces. An initializer turns an exception into the cause of an
// ExceptionInInitializerError, but passes on a java.lang.Error as it is
// (JVMS 5.5). No compiled code can catch either, so the program ends.
static void start_uncaught(bool is_error) {
    fflush(stdout);
    fputs("Exception in thread \"main\" ", stderr);
    if (zjar_initializing != 0 && !is_error) fputs("java.lang.ExceptionInInitializerError\nCaused by: ", stderr);
}

__attribute__((noreturn, cold)) void zjar_uncaught_div_by_zero(void) {
    start_uncaught(false);
    fputs("java.lang.ArithmeticException: / by zero\n", stderr);
    exit(1);
}

__attribute__((noreturn, cold)) void zjar_uncaught_null(const char *message) {
    start_uncaught(false);
    fprintf(stderr, "java.lang.NullPointerException: %s\n", message);
    exit(1);
}

__attribute__((noreturn, cold)) void zjar_uncaught_index(int32_t index, int32_t length) {
    start_uncaught(false);
    fprintf(stderr, "java.lang.ArrayIndexOutOfBoundsException: Index %d out of bounds for length %d\n", (int)index, (int)length);
    exit(1);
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
    // Where the fields that the class declares hold references, in bytes from
    // the start of the object.
    int64_t reference_count;
    const int32_t *references;
    // For casts, among those of all types. The compiled code reads it, and
    // the methods of a class, which follow.
    int64_t number;
    // Of an array with references: a bit for each type, by number, whose
    // objects it can hold.
    const uint8_t *holds;
    // The weak fields that the class declares follow in `references`.
    int64_t weak_count;
};
_Static_assert(sizeof(struct type) == 72, "llvm_emit.zig");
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
    _Alignas(8) char elements[];
};
_Static_assert(sizeof(struct object) == 16, "program.zig");
_Static_assert(offsetof(struct object, count) == 8, "llvm_emit.zig");
_Static_assert(offsetof(struct array, length) == 16, "llvm_emit.zig");
_Static_assert(offsetof(struct array, elements) == 24, "llvm_emit.zig");

static void put_name(const char *name) {
    for (; *name != 0; name++) putc(*name == '/' ? '.' : *name, stderr);
}

// Whether the class comes with Java and not from the JAR.
static bool is_builtin(const char *name) {
    if (name[0] != '[') return strcmp(name, "java/lang/Object") == 0 || strcmp(name, "java/io/PrintStream") == 0;
    while (*name == '[') name++;
    return *name != 'L' || strcmp(name, "Ljava/lang/Object;") == 0;
}

static const char builtin[] = "module java.base of loader 'bootstrap'";
static const char from_jar[] = "unnamed module of loader 'app'";

__attribute__((noreturn, cold)) void zjar_uncaught_cast(const struct object *object, const char *target) {
    const char *name = object->type->name;
    start_uncaught(false);
    fputs("java.lang.ClassCastException: class ", stderr);
    put_name(name);
    fputs(" cannot be cast to class ", stderr);
    put_name(target);
    fputs(" (", stderr);
    put_name(name);
    if (is_builtin(name) == is_builtin(target)) {
        fputs(" and ", stderr);
        put_name(target);
        fprintf(stderr, " are in %s)\n", is_builtin(name) ? builtin : from_jar);
    } else {
        fprintf(stderr, " is in %s; ", is_builtin(name) ? builtin : from_jar);
        put_name(target);
        fprintf(stderr, " is in %s)\n", is_builtin(target) ? builtin : from_jar);
    }
    exit(1);
}

__attribute__((noreturn, cold)) void zjar_uncaught_store(const struct object *object) {
    start_uncaught(false);
    fputs("java.lang.ArrayStoreException: ", stderr);
    put_name(object->type->name);
    fputc('\n', stderr);
    exit(1);
}

// Calls `with` for everything that the object holds, also for null, but not for
// what is in a weak field. A list can be long, so `with` must not call this.
static void each_reference(struct object *object, void (*with)(struct object *)) {
    if (object->type->holds != NULL) {
        struct array *array = (struct array *)object;
        for (int32_t i = 0; i < array->length; i++) with(((struct object **)array->elements)[i]);
    }
    for (const struct type *type = object->type; type != NULL; type = type->super) {
        for (int64_t i = 0; i < type->reference_count; i++) {
            with(*(struct object **)((char *)object + type->references[i]));
        }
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

static void *allocate(size_t size) {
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
    free(object);
#endif
}

// `System.out` starts with this count, and no program can take that many away.
// It has nothing in front, as `allocate` did not make it.
#define constant_count (INT64_C(1) << 62)
static bool is_constant(const struct object *object) {
    return object->count > constant_count / 2;
}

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
    for (const struct type *type = object->type; type != NULL; type = type->super) {
        for (int64_t i = 0; i < type->weak_count; i++) {
            with(*(struct object **)((char *)object + type->references[type->reference_count + i]));
        }
    }
}
#endif

// Those without a count whose own references are not released yet.
static struct object *dying;

static void release(struct object *object) {
    if (object == NULL || --object->count != 0) return;
    object->next = dying;
    dying = object;
}

// Called when the last count is gone. What the object holds loses one each.
void zjar_free(struct object *object) {
    object->next = NULL;
    dying = object;
    while (dying != NULL) {
        object = dying;
        dying = object->next;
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

static void *allocate_or_exit(size_t size) {
    void *memory = allocate(size);
    if (memory != NULL) return memory;
    start_uncaught(true);
    fputs("java.lang.OutOfMemoryError: Java heap space\n", stderr);
    exit(1);
}

struct object *zjar_new_object(const struct type *type) {
    struct object *object = allocate_or_exit(type->size);
    object->type = type;
    object->count = 1;
    return object;
}

static void check_size(int32_t length) {
    if (length >= 0) return;
    start_uncaught(false);
    fprintf(stderr, "java.lang.NegativeArraySizeException: %d\n", (int)length);
    exit(1);
}

struct array *zjar_new_array(const struct type *type, int32_t length) {
    check_size(length);
    struct array *array = allocate_or_exit(sizeof(struct array) + (size_t)length * type->size);
    array->object.type = type;
    array->object.count = 1;
    array->length = length;
    return array;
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
// int32_t. Each one is checked, also when an earlier one is 0.
struct array *zjar_new_arrays(const struct type *type, int32_t count, ...) {
    int32_t sizes[255];
    va_list list;
    va_start(list, count);
    for (int32_t i = 0; i < count; i++) {
        sizes[i] = va_arg(list, int32_t);
        check_size(sizes[i]);
    }
    va_end(list);
    return new_arrays(type, sizes, count);
}

extern void zjar_entry(void);

int main(void) {
    zjar_entry();
#ifdef ZJAR_REPORT_LEAKS
    report_leaks();
#endif
    return 0;
}
