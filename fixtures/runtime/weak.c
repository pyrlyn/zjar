// Checks when the memory of an object that a weak field holds goes. A program
// cannot see that. This file replaces the allocator of src/runtime.c to count.
#include <stdlib.h>

static int blocks;

static void *counted_calloc(size_t count, size_t size) {
    blocks++;
    return calloc(count, size);
}

static void counted_free(void *memory) {
    blocks--;
    free(memory);
}

#define calloc counted_calloc
#define free counted_free
#define ZJAR_WEAK_FIELDS
#include "../../src/runtime.c"

struct node {
    struct object object;
    struct object *left, *right, *weak;
};

struct object **const zjar_roots[] = {NULL};
const int64_t zjar_root_count = 0;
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

static const struct type type = {
    .name = "Node", .size = sizeof(struct node), .reference_count = 2, .references = (const int32_t[]){16, 24, 32}, .weak_count = 1};

static void expect(int line, int expected) {
    if (blocks == expected) return;
    fprintf(stderr, "line %d: %d blocks, expected %d\n", line, blocks, expected);
    exit(1);
}
#define EXPECT(expected) expect(__LINE__, expected)

static struct node *node(void) {
    return (struct node *)zjar_new_object(&type);
}

static void hold(struct node *holder, struct node *held) {
    zjar_store_weak(&holder->weak, held == NULL ? NULL : &held->object);
}

void zjar_entry(void) {
    // An object that no weak field holds goes at once.
    zjar_free(&node()->object);
    EXPECT(0);

    // One that two fields hold stays until both have another value.
    struct node *a = node(), *b = node(), *held = node();
    hold(a, held);
    hold(b, held);
    zjar_free(&held->object);
    EXPECT(3);
    hold(a, NULL);
    EXPECT(3);
    hold(b, a);
    EXPECT(2);

    // Or until the object with the field goes.
    held = node();
    hold(a, held);
    zjar_free(&held->object);
    EXPECT(3);
    zjar_free(&a->object);
    EXPECT(2);
    zjar_free(&b->object);
    EXPECT(0);

    // Each of three that go together is marked as freed, also with a field
    // that holds itself or one that goes later or earlier. The first holds the
    // other two, so that both wait in the list of zjar_free at the same time.
    struct node *watch[3], *tree[3];
    for (int i = 0; i < 3; i++) {
        watch[i] = node();
        tree[i] = node();
        hold(watch[i], tree[i]);
    }
    tree[0]->left = &tree[1]->object;
    tree[0]->right = &tree[2]->object;
    hold(tree[0], tree[2]);
    hold(tree[1], tree[1]);
    hold(tree[2], tree[0]);
    zjar_free(&tree[0]->object);
    for (int i = 0; i < 3; i++) {
        if (watch[i]->weak->count != 0) {
            fprintf(stderr, "object %d is not marked as freed\n", i);
            exit(1);
        }
    }
    EXPECT(6);
    for (int i = 0; i < 3; i++) zjar_free(&watch[i]->object);
    EXPECT(0);
}
