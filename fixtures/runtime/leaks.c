// Checks the report that rule 5 of docs/arc-weak-policy.md asks for. Compiled
// code frees every object, so a program cannot test it: this file does what a
// miscounted one would do. Built together with src/runtime.c.
#include <stdint.h>
#include <stddef.h>

struct array;
struct object;
// As llvm_emit.zig writes them.
struct type {
    const char *name;
    size_t size;
    const struct type *component;
    const struct type *super;
    int64_t reference_count;
    const int32_t *references;
    int64_t number;
    const uint8_t *holds;
    int64_t weak_count;
};
struct array *zjar_new_array(const struct type *type, int32_t length);
struct array *zjar_new_arrays(const struct type *type, int32_t count, ...);
struct object *zjar_new_object(const struct type *type);
void zjar_free(void *object);

// Only compiled code reads what an array can hold.
static const uint8_t any[] = {255};
static const struct type booleans = {"boolean[]", 1, NULL}, chars = {"char[]", 2, NULL},
                         floats = {"float[]", 4, NULL}, ints = {"int[]", 4, NULL}, longs = {"long[]", 8, NULL},
                         rows = {"short[][]", 8, &(const struct type){"short[]", 2, NULL}, .holds = any},
                         bytes = {"byte[][]", 8, &(const struct type){"byte[]", 1, NULL}, .holds = any};

// A Sub has a reference of its own at offset 32, and one from Base at 16. A type
// lists those of the types above it too.
static const struct type object = {"java/lang/Object", 16},
                         base = {"Base", 24, NULL, &object, 1, (const int32_t[]){16}},
                         sub = {"Sub", 40, NULL, &base, 2, (const int32_t[]){32, 16}};

static void *field, *table, *empty, *kept;
void **const zjar_roots[] = {&field, &table, &empty, &kept};
const int64_t zjar_root_count = 4;
const int64_t zjar_type_count = 0;
const int64_t zjar_package_count = 0;
const struct { const char *name, *module; } zjar_packages[1];
const int64_t zjar_constant_strings = 0;
struct array *const zjar_constants[1];

// Nothing here throws.
const void *const zjar_maps = NULL;
const struct { const char *class_name, *method, *file; } zjar_frames[1];
const struct type *const zjar_thrown_types[9] = {NULL};
const struct type *const zjar_string_type = NULL;

static struct object *new_sub(void *inherited, void *own) {
    struct object *made = zjar_new_object(&sub);
    ((void **)made)[2] = inherited;
    ((void **)made)[4] = own;
    return made;
}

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
    // So does what the fields of an object hold.
    zjar_free(new_sub(zjar_new_object(&object), zjar_new_array(&floats, 1)));
    kept = new_sub(zjar_new_object(&base), zjar_new_object(&object));
    new_sub(zjar_new_object(&object), NULL);
}
