// Checks the report that rule 5 of docs/arc-weak-policy.md asks for. Compiled
// code frees every array, so a program cannot test it: this file does what a
// miscounted one would do. Built together with src/runtime.c.
#include <stdint.h>
#include <stddef.h>

struct array;
// As llvm_emit.zig writes them.
struct type {
    const char *name;
    size_t size;
    const struct type *component;
};
struct array *zjar_new_array(const struct type *type, int32_t length);
struct array *zjar_new_arrays(const struct type *type, int32_t count, ...);
void zjar_free(struct array *array);

static const struct type booleans = {"boolean[]", 1, NULL}, chars = {"char[]", 2, NULL},
                         floats = {"float[]", 4, NULL}, ints = {"int[]", 4, NULL}, longs = {"long[]", 8, NULL},
                         rows = {"short[][]", 8, &(const struct type){"short[]", 2, NULL}},
                         bytes = {"byte[][]", 8, &(const struct type){"byte[]", 1, NULL}};

static struct array *field, *table, *empty;
struct array **const zjar_roots[] = {&field, &table, &empty};
const int64_t zjar_root_count = 3;

void zjar_entry(void) {
    zjar_free(zjar_new_array(&ints, 1));
    field = zjar_new_array(&booleans, 2);
    zjar_new_array(&longs, 3);
    zjar_free(zjar_new_array(&floats, 4));
    zjar_new_array(&chars, 0);
    // The rows go with their array, stay with it, or leak with it.
    zjar_free(zjar_new_arrays(&rows, 2, 2, 3));
    table = zjar_new_arrays(&rows, 2, 2, 3);
    zjar_new_arrays(&bytes, 2, 1, 3);
}
