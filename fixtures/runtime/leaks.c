// Checks the report that rule 5 of docs/arc-weak-policy.md asks for. Compiled
// code frees every array, so a program cannot test it: this file does what a
// miscounted one would do. Built together with src/runtime.c.
#include <stdint.h>
#include <stddef.h>

struct array;
struct array *zjar_new_array(int32_t type_code, int32_t length);
void zjar_free(struct array *array);

static struct array *field, *empty;
struct array **const zjar_roots[] = {&field, &empty};
const int64_t zjar_root_count = 2;

void zjar_entry(void) {
    zjar_free(zjar_new_array(10, 1));
    field = zjar_new_array(4, 2);
    zjar_new_array(11, 3);
    zjar_free(zjar_new_array(6, 4));
    zjar_new_array(5, 0);
}
