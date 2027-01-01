// The threads of a program that uses java.lang.Thread. runtime.c includes this.
//
// One thread at a time has the turn, and only that one runs code of the program
// or touches what the runtime knows. So counts need not be atomic, and no
// thread can free what another one is just reading from a field. A thread gives
// the turn away while it waits, and else when `zjar_yield` says that others
// have waited for some time (`zjar_poll` in llvm_emit.zig).

enum rest {
    // It runs, or could.
    awake,
    // It waits to lock an object, or for the initializer of a class.
    entering,
    awaiting,
    sleeping,
    parked,
    // `main` has ended and waits for the others.
    finishing,
};

struct thread {
    // In `threads`.
    struct thread *next, *previous;
    // The next one that waits for the turn, or for the same object.
    struct thread *behind;
    // Of java.lang.Thread. For the first thread null until the program asks.
    struct object *object;
    struct array *name;
    pthread_cond_t called;
    enum rest rest;
    bool timed, daemon;
    // Whether another thread woke it from `Object.wait`.
    bool notified;
    // What class it waits for.
    struct thread **initializer;
    uintptr_t limit;
    // Its place on the stack, when it does not have the turn.
    void *const *frame;
    // The kqueue with which it waits for a process, or 0.
    int events;
};

struct queue { struct thread *first, *last; };

static struct thread first_thread = {.next = &first_thread, .previous = &first_thread, .called = PTHREAD_COND_INITIALIZER};
// Null while all of them wait.
static struct thread *current = &first_thread;
static struct queue ready;
// How many keep the program from ending, without the first one.
static int64_t others;

// Guards the turn: `current`, `ready`, and `rest` and `timed` of each thread.
static pthread_mutex_t gate = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t someone_waits = PTHREAD_COND_INITIALIZER;
static uint64_t turns;
int32_t zjar_yield;
enum { turn_nanos = 5000000 };

static void add(struct queue *queue, struct thread *thread) {
    thread->behind = NULL;
    if (queue->first == NULL) queue->first = thread;
    else queue->last->behind = thread;
    queue->last = thread;
}

static struct thread *take_first(struct queue *queue) {
    struct thread *thread = queue->first;
    if (thread != NULL) queue->first = thread->behind;
    return thread;
}

static void take_out(struct queue *queue, struct thread *thread) {
    struct thread *before = NULL;
    for (struct thread *at = queue->first; at != NULL; before = at, at = at->behind) {
        if (at != thread) continue;
        if (before == NULL) queue->first = at->behind;
        else before->behind = at->behind;
        if (queue->last == at) queue->last = before;
        return;
    }
}

// The rest up to `leave_turn` needs `gate`.

static void give_turn_to(struct thread *thread) {
    current = thread;
    turns++;
    __atomic_store_n(&zjar_yield, 0, __ATOMIC_RELAXED);
    if (thread == NULL) return;
    zjar_stack_limit = thread->limit;
    pthread_cond_signal(&thread->called);
}

static void line_up(struct thread *thread) {
    thread->rest = awake;
    thread->timed = false;
    if (current == NULL) {
        give_turn_to(thread);
        return;
    }
    if (ready.first == NULL) pthread_cond_signal(&someone_waits);
    add(&ready, thread);
}

static struct timespec span_of(int64_t nanos) {
    return (struct timespec){.tv_sec = nanos / 1000000000, .tv_nsec = nanos % 1000000000};
}

static void await_turn(struct thread *self, int64_t end) {
    while (current != self) {
        if (!self->timed) {
            pthread_cond_wait(&self->called, &gate);
            continue;
        }
        int64_t left = end - (int64_t)clock_gettime_nsec_np(CLOCK_UPTIME_RAW);
        if (left > 0) {
            struct timespec span = span_of(left);
            pthread_cond_timedwait_relative_np(&self->called, &gate, &span);
        } else line_up(self);
    }
}

// While the system does something that can take long. In between, the thread
// must not touch anything that others can see.
static struct thread *leave_turn(void) {
    struct thread *self = current;
    pthread_mutex_lock(&gate);
    self->frame = __builtin_frame_address(0);
    give_turn_to(take_first(&ready));
    pthread_mutex_unlock(&gate);
    return self;
}

static void enter_turn(struct thread *self) {
    int error = errno;
    pthread_mutex_lock(&gate);
    line_up(self);
    await_turn(self, 0);
    pthread_mutex_unlock(&gate);
    errno = error;
}

// Waits until another thread calls `wake`, or for that many nanoseconds, if they
// are not below 0.
static void rest(enum rest why, int64_t nanos) {
    struct thread *self = current;
    int64_t end = 0;
    bool timed = nanos >= 0 && !__builtin_add_overflow((int64_t)clock_gettime_nsec_np(CLOCK_UPTIME_RAW), nanos, &end);
    pthread_mutex_lock(&gate);
    self->frame = __builtin_frame_address(0);
    self->rest = why;
    self->timed = timed;
    give_turn_to(take_first(&ready));
    await_turn(self, end);
    pthread_mutex_unlock(&gate);
}

// If it rests for one of these reasons, as bits.
static void wake(struct thread *thread, unsigned reasons) {
    pthread_mutex_lock(&gate);
    if ((reasons >> thread->rest & 1) != 0) line_up(thread);
    pthread_mutex_unlock(&gate);
}

// Another thread waited for some time, or this one has nothing to do.
void zjar_switch(void) {
    struct thread *self = current;
    pthread_mutex_lock(&gate);
    self->frame = __builtin_frame_address(0);
    struct thread *next = take_first(&ready);
    if (next == NULL) {
        __atomic_store_n(&zjar_yield, 0, __ATOMIC_RELAXED);
    } else {
        add(&ready, self);
        give_turn_to(next);
        await_turn(self, 0);
    }
    pthread_mutex_unlock(&gate);
}

// Runs beside the threads of the program. If one waits for the turn, this looks
// from time to time whether it is still the same turn.
static void *watch(void *nothing) {
    (void)nothing;
    pthread_mutex_lock(&gate);
    while (true) {
        while (ready.first == NULL) pthread_cond_wait(&someone_waits, &gate);
        uint64_t seen = turns;
        struct timespec span = span_of(turn_nanos);
        pthread_mutex_unlock(&gate);
        nanosleep(&span, NULL);
        pthread_mutex_lock(&gate);
        if (turns == seen && ready.first != NULL) __atomic_store_n(&zjar_yield, 1, __ATOMIC_RELAXED);
    }
}

// An object that is locked, or that a thread waits for.
struct monitor {
    struct monitor *next;
    // With a count, so that no other object gets its address.
    struct object *object;
    struct thread *owner;
    int64_t depth;
    // Threads that hold on to this although they are not the owner.
    int64_t users;
    struct queue entering, waiting;
    // A reference went to the queue with this lock while a thread had it.
    bool announced;
};
static struct { struct monitor **all; size_t size, count; struct monitor *unused; } monitors;

static struct monitor **monitor_at(const struct object *object) {
    struct monitor **at = &monitors.all[((uintptr_t)object >> 4) * 0x9E3779B97F4A7C15 >> 32 & (monitors.size - 1)];
    while (*at != NULL && (*at)->object != object) at = &(*at)->next;
    return at;
}

static void more_monitors(void) {
    struct monitor **old = monitors.all;
    size_t size = monitors.size;
    monitors.size = size == 0 ? 64 : 2 * size;
    monitors.all = calloc(monitors.size, sizeof *monitors.all);
    if (monitors.all == NULL) out_of_memory();
    for (size_t i = 0; i < size; i++) {
        for (struct monitor *monitor = old[i], *next; monitor != NULL; monitor = next) {
            next = monitor->next;
            monitor->next = NULL;
            *monitor_at(monitor->object) = monitor;
        }
    }
    free(old);
}

static struct monitor *monitor_of(struct object *object) {
    if (monitors.count == monitors.size) more_monitors();
    struct monitor **at = monitor_at(object);
    if (*at != NULL) return *at;
    struct monitor *made = monitors.unused;
    if (made != NULL) monitors.unused = made->next;
    else if ((made = malloc(sizeof *made)) == NULL) out_of_memory();
    *made = (struct monitor){.object = object};
    object->count++;
    monitors.count++;
    return *at = made;
}

static void enter_monitor(struct monitor *monitor, int64_t depth) {
    monitor->users++;
    while (monitor->owner != NULL) {
        add(&monitor->entering, current);
        rest(entering, -1);
    }
    monitor->users--;
    monitor->owner = current;
    monitor->depth = depth;
}

void zjar_lock(struct object *object) {
    struct monitor *monitor = monitor_of(object);
    if (monitor->owner == current) monitor->depth++;
    else enter_monitor(monitor, 1);
}

bool zjar_is_not_locked(const struct object *object) {
    if (monitors.size == 0) return true;
    const struct monitor *monitor = *monitor_at(object);
    return monitor == NULL || monitor->owner != current;
}

static void leave_monitor(struct monitor *monitor) {
    monitor->owner = NULL;
    struct thread *next = take_first(&monitor->entering);
    if (next != NULL) wake(next, 1 << entering);
}

// The caller has a count of its own.
void zjar_unlock(struct object *object) {
    struct monitor **at = monitor_at(object), *monitor = *at;
    if (--monitor->depth != 0) return;
    leave_monitor(monitor);
    if (monitor->users != 0) return;
    *at = monitor->next;
    monitor->next = monitors.unused;
    monitors.unused = monitor;
    monitors.count--;
    object->count--;
}

void zjar_await_unlocked(struct object *object) {
    if (monitors.count == 0) return;
    const struct monitor *monitor = *monitor_at(object);
    if (monitor == NULL || monitor->owner == NULL || monitor->owner == current) return;
    zjar_lock(object);
    zjar_unlock(object);
}

// The next functions are the `native` methods of Thread.java. An object that
// they get is locked by this thread, where that matters.

int32_t zjar_thread_waits(struct object *object, int64_t nanos) {
    struct monitor *monitor = monitor_of(object);
    if (monitor->announced) {
        monitor->announced = false;
        return true;
    }
    struct thread *self = current;
    int64_t depth = monitor->depth;
    monitor->users++;
    leave_monitor(monitor);
    self->notified = false;
    add(&monitor->waiting, self);
    rest(awaiting, nanos);
    if (!self->notified) take_out(&monitor->waiting, self);
    enter_monitor(monitor, depth);
    monitor->users--;
    return self->notified;
}

// They cannot go on before this thread unlocks the object, so they wait for that.
void zjar_thread_notify(struct object *object, int32_t all) {
    struct monitor *monitor = monitor_of(object);
    do {
        struct thread *thread = monitor->waiting.first;
        if (thread == NULL) return;
        pthread_mutex_lock(&gate);
        // If not, its time is over or it was interrupted, and it already waits
        // for its turn. It takes itself out.
        bool still = thread->rest == awaiting;
        if (still) {
            thread->rest = entering;
            thread->timed = false;
        }
        pthread_mutex_unlock(&gate);
        take_first(&monitor->waiting);
        thread->notified = true;
        if (still) add(&monitor->entering, thread);
    } while (all != 0);
}

#ifdef ZJAR_REFERENCES
// Like `notifyAll` in ReferenceQueue.java. An object can be freed anywhere, so
// the thread does not wait for the lock here.
static void announce(struct object *lock) {
    if (monitors.count == 0 || *monitor_at(lock) == NULL) return;
    struct monitor *monitor = *monitor_at(lock);
    if (monitor->owner != NULL) {
        monitor->announced = true;
        return zjar_thread_notify(lock, true);
    }
    zjar_lock(lock);
    zjar_thread_notify(lock, true);
    zjar_unlock(lock);
}
#endif

int32_t zjar_thread_has_locked(const struct object *object) {
    return !zjar_is_not_locked(object);
}

struct object *zjar_thread_current(void) {
    if (current->object != NULL) current->object->count++;
    return current->object;
}

int64_t zjar_thread_adopt(struct object *object, struct array *name) {
    retain(object);
    retain(&name->object);
    current->object = object;
    current->name = name;
    return (int64_t)current;
}

// llvm_emit.zig makes it from `Thread.enter`.
struct throwable *zjar_thread_enter(struct object *object);

static void link_thread(struct thread *made) {
    retain(made->object);
    retain(&made->name->object);
    made->next = &first_thread;
    made->previous = first_thread.previous;
    made->previous->next = first_thread.previous = made;
}

static void *run_thread(void *made) {
    struct thread *self = made;
    pthread_mutex_lock(&gate);
    await_turn(self, 0);
    pthread_mutex_unlock(&gate);
    drop((struct object *)zjar_thread_enter(self->object));
    drop(self->object);
    drop(&self->name->object);
    self->next->previous = self->previous;
    self->previous->next = self->next;
    if (!self->daemon && --others == 0) wake(&first_thread, 1 << finishing);
    leave_turn();
    pthread_cond_destroy(&self->called);
    free(self);
    return NULL;
}

static struct thread *make_thread(struct object *object, struct array *name, int32_t daemon, int64_t stack, void *(*run)(void *)) {
    static bool watched;
    pthread_attr_t with;
    pthread_t id;
    size_t size = pthread_get_stacksize_np(pthread_self()), page = (size_t)getpagesize();
    // The program can ask for less than the first thread has, or for more.
    if (stack > 0 && stack < INT64_C(1) << 40) size = ((size_t)stack + stack_reserve + page) / page * page;
    struct thread *made = calloc(1, sizeof *made);
    if (made == NULL) out_of_memory();
    pthread_cond_init(&made->called, NULL);
    made->object = object;
    made->name = name;
    made->daemon = daemon != 0;
    pthread_attr_init(&with);
    pthread_attr_setdetachstate(&with, PTHREAD_CREATE_DETACHED);
    if ((!watched && pthread_create(&id, &with, watch, NULL) != 0) || pthread_attr_setstacksize(&with, size) != 0 || pthread_create(&id, &with, run, made) != 0)
        end_without("unable to create native thread: possibly out of memory or process/resource limits reached");
    watched = true;
    pthread_attr_destroy(&with);
    made->limit = (uintptr_t)pthread_get_stackaddr_np(id) - size + stack_reserve;
    return made;
}

int64_t zjar_thread_begin(struct object *object, struct array *name, int32_t daemon, int64_t stack) {
    struct thread *made = make_thread(object, name, daemon, stack, run_thread);
    if (!made->daemon) others++;
    link_thread(made);
    pthread_mutex_lock(&gate);
    line_up(made);
    pthread_mutex_unlock(&gate);
    return (int64_t)made;
}

static int32_t signal_number;

int32_t zjar_thread_signal(void) {
    return signal_number;
}

// A thread of the program from when a signal comes.
static void *await_signal(void *made) {
    struct thread *self = made;
    char number;
    ssize_t size;
    do size = read(signal_pipe[0], &number, 1);
    while (size < 0 && errno == EINTR);
    if (size != 1) return NULL;
    enter_turn(self);
    signal_number = number;
    link_thread(self);
    return run_thread(self);
}

int64_t zjar_thread_await_signal(struct object *object, struct array *name) {
    if (pipe(signal_pipe) != 0) return 0;
    for (int i = 0; i < 2; i++) fcntl(signal_pipe[i], F_SETFD, FD_CLOEXEC);
    fcntl(signal_pipe[1], F_SETFL, O_NONBLOCK);
    struct thread *made = make_thread(object, name, true, 0, await_signal);
    has_listener = true;
    return (int64_t)made;
}

void zjar_thread_turn(void) {
    zjar_switch();
}

void zjar_thread_sleep(int64_t nanos) {
    rest(sleeping, nanos);
}

void zjar_thread_park(int64_t nanos) {
    rest(parked, nanos);
}

void zjar_thread_unpark(int64_t place) {
    wake((struct thread *)place, 1 << parked);
}

void zjar_thread_interrupt(int64_t place) {
    struct thread *thread = (struct thread *)place;
    if (thread->events != 0) {
        struct kevent event;
        EV_SET(&event, 0, EVFILT_USER, 0, NOTE_TRIGGER, 0, NULL);
        kevent(thread->events, &event, 1, NULL, 0, NULL);
    }
    wake(thread, 1 << awaiting | 1 << sleeping | 1 << parked);
}

void zjar_thread_rename(int64_t place, struct array *name) {
    struct thread *thread = (struct thread *)place;
    retain(&name->object);
    drop(&thread->name->object);
    thread->name = name;
}

// The places in `states` of Thread.java.
int32_t zjar_thread_state(int64_t place) {
    const struct thread *thread = (const struct thread *)place;
    switch (thread->rest) {
        case entering: return thread->initializer == NULL ? 1 : 0;
        case awaiting:
        case sleeping:
        case parked: return thread->timed ? 3 : 2;
        default: return 0;
    }
}

// Returns how many there are. The first thread counts once it has an object.
int32_t zjar_thread_all(struct array *into) {
    int32_t count = 0;
    struct thread *thread = &first_thread;
    do {
        if (thread->object == NULL) continue;
        if (into != NULL && count < into->length) {
            retain(thread->object);
            ((struct object **)into->elements)[count] = thread->object;
        }
        count++;
    } while ((thread = thread->next) != &first_thread);
    return count;
}

void zjar_thread_trace(struct throwable *into, int64_t place) {
    drop((struct object *)into->trace);
    drop((struct object *)into->elements);
    into->elements = NULL;
    into->trace = trace_from(((const struct thread *)place)->frame, NULL, false, most_frames);
}

void zjar_thread_finish(void) {
    while (others != 0) rest(finishing, -1);
}

void zjar_thread_say(const struct array *string) {
    print(true, units_of(string), (size_t)string->length);
}

// Begins the initialization of a class: 0 if this thread has to do it, 1 if it
// already does, and 2 if another thread did something in between (JVMS 5.5,
// steps 2 to 4).
int32_t zjar_init_begin(struct thread **owner) {
    if (*owner == NULL) {
        *owner = current;
        return 0;
    }
    if (*owner == current) return 1;
    current->initializer = owner;
    rest(entering, -1);
    return 2;
}

void zjar_init_end(struct thread **owner) {
    *owner = NULL;
    for (struct thread *thread = first_thread.next; ; thread = thread->next) {
        if (thread->initializer == owner) {
            thread->initializer = NULL;
            wake(thread, 1 << entering);
        }
        if (thread == &first_thread) return;
    }
}

// Whether nothing of the program is left that can hold objects.
static bool end_threads(void) {
    if (first_thread.next != &first_thread) return false;
    drop(first_thread.object);
    if (first_thread.name != NULL) drop(&first_thread.name->object);
    return true;
}
