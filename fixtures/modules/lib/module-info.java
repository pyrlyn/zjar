module lib {
    requires transitive base;
    exports lib.api;
    exports lib.inner to app;
    opens lib.open to app;
}
