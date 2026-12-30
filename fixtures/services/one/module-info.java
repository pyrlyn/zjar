module one {
    requires api;
    provides api.Service with one.Plain, one.Made, one.Lambda;
    provides api.Other with one.Another, one.Another.Nested;
}
