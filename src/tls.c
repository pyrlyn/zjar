// TLS for clients and signatures of certificates, by the Security framework of
// macOS, and ciphers, by CommonCrypto. runtime.c includes this file if a program
// can use it. zjar has no headers of the system's frameworks, so the functions
// of Security are looked up when the first connection needs them.
//
// Nothing here waits for a connection. Tls.java moves the bytes between a
// socket and the two buffers of `struct tls`. Each function needs the turn.

#include <arm_neon.h>

typedef const void *cf;
typedef int32_t status;

enum {
    tls_would_block = -9803,
    tls_ended = -9805,
    tls_checks_server = -9841,
    tls_unavailable = -1,
};

static struct {
    cf (*SSLCreateContext)(cf, int, int);
    status (*SSLSetIOFuncs)(cf, status (*)(cf, void *, size_t *), status (*)(cf, const void *, size_t *));
    status (*SSLSetConnection)(cf, cf);
    status (*SSLSetPeerDomainName)(cf, const char *, size_t);
    status (*SSLSetSessionOption)(cf, int, unsigned char);
    status (*SSLSetProtocolVersionMin)(cf, int);
    status (*SSLSetCertificate)(cf, cf);
    status (*SSLHandshake)(cf);
    status (*SSLRead)(cf, void *, size_t, size_t *);
    status (*SSLWrite)(cf, const void *, size_t, size_t *);
    status (*SSLClose)(cf);
    status (*SSLCopyPeerTrust)(cf, cf *);
    status (*SSLGetNegotiatedCipher)(cf, uint16_t *);
    cf (*SecPolicyCreateSSL)(unsigned char, cf);
    cf (*SecCertificateCreateWithData)(cf, cf);
    cf (*SecCertificateCopyData)(cf);
    cf (*SecIdentityCreate)(cf, cf, cf);
    status (*SecTrustSetPolicies)(cf, cf);
    status (*SecTrustCreateWithCertificates)(cf, cf, cf *);
    status (*SecTrustCopyAnchorCertificates)(cf *);
    bool (*SecTrustEvaluateWithError)(cf, cf *);
    cf (*SecKeyCreateWithData)(cf, cf, cf *);
    unsigned char (*SecKeyVerifySignature)(cf, cf, cf, cf, cf *);
    cf (*SecKeyCreateSignature)(cf, cf, cf, cf *);
    cf (*SecKeyCreateEncryptedData)(cf, cf, cf, cf *);
    cf (*SecKeyCopyKeyExchangeResult)(cf, cf, cf, cf, cf *);
    cf (*SecKeyCreateRandomKey)(cf, cf *);
    cf (*SecKeyCopyExternalRepresentation)(cf, cf *);
    cf (*CFNumberCreate)(cf, long, const void *);
    cf (*CFDictionaryCreate)(cf, const cf *, const cf *, long, cf, cf);
    cf (*CFDataCreate)(cf, const void *, long);
    const unsigned char *(*CFDataGetBytePtr)(cf);
    long (*CFDataGetLength)(cf);
    cf (*CFArrayCreateMutable)(cf, long, cf);
    void (*CFArrayAppendValue)(cf, cf);
    long (*CFArrayGetCount)(cf);
    cf (*CFArrayGetValueAtIndex)(cf, long);
    cf (*CFStringCreateWithCString)(cf, const char *, uint32_t);
    long (*CFErrorGetCode)(cf);
    void (*CFRelease)(cf);
    cf kCFTypeArrayCallBacks, kCFTypeDictionaryKeyCallBacks, kCFTypeDictionaryValueCallBacks;
    cf kSecAttrKeyType, kSecAttrKeyTypeRSA, kSecAttrKeyTypeECSECPrimeRandom, kSecAttrKeyClass, kSecAttrKeyClassPublic, kSecAttrKeyClassPrivate, kSecAttrKeySizeInBits;
    cf kSecKeyAlgorithmRSASignatureRaw, kSecKeyAlgorithmRSAEncryptionRaw, kSecKeyAlgorithmECDSASignatureDigestX962, kSecKeyAlgorithmECDHKeyExchangeStandard;
} tls_calls;

static bool find_tls(void) {
    static int found;
    if (found != 0) return found > 0;
    found = -1;
    // The first one brings the second one with it.
    void *library = dlopen("/System/Library/Frameworks/Security.framework/Security", RTLD_LAZY);
    if (library == NULL) return false;
#define FIND(name) if ((*(void **)&tls_calls.name = dlsym(library, #name)) == NULL) return false
    FIND(SSLCreateContext);
    FIND(SSLSetIOFuncs);
    FIND(SSLSetConnection);
    FIND(SSLSetPeerDomainName);
    FIND(SSLSetSessionOption);
    FIND(SSLSetProtocolVersionMin);
    FIND(SSLSetCertificate);
    FIND(SSLHandshake);
    FIND(SSLRead);
    FIND(SSLWrite);
    FIND(SSLClose);
    FIND(SSLCopyPeerTrust);
    FIND(SSLGetNegotiatedCipher);
    FIND(SecPolicyCreateSSL);
    FIND(SecCertificateCreateWithData);
    FIND(SecCertificateCopyData);
    FIND(SecIdentityCreate);
    FIND(SecTrustSetPolicies);
    FIND(SecTrustCreateWithCertificates);
    FIND(SecTrustCopyAnchorCertificates);
    FIND(SecTrustEvaluateWithError);
    FIND(SecKeyCreateWithData);
    FIND(SecKeyVerifySignature);
    FIND(SecKeyCreateSignature);
    FIND(SecKeyCreateEncryptedData);
    FIND(SecKeyCopyKeyExchangeResult);
    FIND(SecKeyCreateRandomKey);
    FIND(SecKeyCopyExternalRepresentation);
    FIND(CFNumberCreate);
    FIND(CFDictionaryCreate);
    FIND(CFDataCreate);
    FIND(CFDataGetBytePtr);
    FIND(CFDataGetLength);
    FIND(CFArrayCreateMutable);
    FIND(CFArrayAppendValue);
    FIND(CFArrayGetCount);
    FIND(CFArrayGetValueAtIndex);
    FIND(CFStringCreateWithCString);
    FIND(CFErrorGetCode);
    FIND(CFRelease);
    FIND(kCFTypeArrayCallBacks);
    FIND(kCFTypeDictionaryKeyCallBacks);
    FIND(kCFTypeDictionaryValueCallBacks);
    FIND(kSecAttrKeyType);
    FIND(kSecAttrKeyTypeRSA);
    FIND(kSecAttrKeyTypeECSECPrimeRandom);
    FIND(kSecAttrKeyClass);
    FIND(kSecAttrKeyClassPublic);
    FIND(kSecAttrKeyClassPrivate);
    FIND(kSecAttrKeySizeInBits);
    FIND(kSecKeyAlgorithmRSASignatureRaw);
    FIND(kSecKeyAlgorithmRSAEncryptionRaw);
    FIND(kSecKeyAlgorithmECDSASignatureDigestX962);
    FIND(kSecKeyAlgorithmECDHKeyExchangeStandard);
#undef FIND
    found = 1;
    return true;
}

struct buffer {
    char *bytes;
    size_t start, end, room;
};

static void put_in(struct buffer *buffer, const void *bytes, size_t count) {
    if (buffer->start == buffer->end) buffer->start = buffer->end = 0;
    if (buffer->end + count > buffer->room) {
        size_t room = 2 * (buffer->end + count);
        buffer->bytes = realloc(buffer->bytes, room);
        if (buffer->bytes == NULL) out_of_memory();
        buffer->room = room;
    }
    memcpy(buffer->bytes + buffer->end, bytes, count);
    buffer->end += count;
}

static size_t take_from(struct buffer *buffer, void *bytes, size_t count) {
    size_t there = buffer->end - buffer->start;
    if (count > there) count = there;
    if (count > 0) memcpy(bytes, buffer->bytes + buffer->start, count);
    buffer->start += count;
    return count;
}

struct tls {
    cf context;
    struct buffer in, out;
    // What the server sent, until it waits for the client: whole records, the
    // messages of the handshake in them, the certificates, and how it asked
    // who the client is.
    struct buffer records, messages, certificates, request;
    bool is_said;
    // The other side sends nothing more.
    bool ended;
};

static size_t size_at(const struct buffer *buffer, size_t at, int count) {
    size_t size = 0;
    while (count-- > 0) size = size << 8 | (unsigned char)buffer->bytes[buffer->start + at++];
    return size;
}

// Finds the certificates among what the server sends, which nothing hides
// before TLS 1.3. The system only tells those that it needs itself, and Java
// shows all of them. It tells little of how the server asks for the client's.
static void find_messages(struct tls *tls) {
    struct buffer *records = &tls->records, *messages = &tls->messages;
    while (!tls->is_said && records->end - records->start >= 5) {
        size_t size = size_at(records, 3, 2);
        if (records->end - records->start < 5 + size) break;
        size_t kind = size_at(records, 0, 1);
        if (kind == 22) put_in(messages, records->bytes + records->start + 5, size);
        else if (kind != 21) tls->is_said = true;
        records->start += 5 + size;
        while (!tls->is_said && messages->end - messages->start >= 4) {
            size = size_at(messages, 1, 3);
            if (messages->end - messages->start < 4 + size) break;
            size_t type = size_at(messages, 0, 1);
            const char *content = messages->bytes + messages->start + 4;
            if (type == 11 && size >= 3 && tls->certificates.end == 0) put_in(&tls->certificates, content + 3, size - 3);
            else if (type == 13 && tls->request.end == 0) put_in(&tls->request, content, size);
            else if (type == 14) tls->is_said = true;
            messages->start += 4 + size;
        }
    }
}

static status tls_reads(cf connection, void *bytes, size_t *count) {
    struct tls *tls = (struct tls *)connection;
    size_t wanted = *count;
    *count = take_from(&tls->in, bytes, wanted);
    return *count == wanted ? 0 : tls->ended ? tls_ended : tls_would_block;
}

static status tls_writes(cf connection, const void *bytes, size_t *count) {
    put_in(&((struct tls *)connection)->out, bytes, *count);
    return 0;
}

void zjar_tls_free(int64_t handle) {
    struct tls *tls = (struct tls *)handle;
    if (tls->context != NULL) tls_calls.CFRelease(tls->context);
    free(tls->in.bytes);
    free(tls->out.bytes);
    free(tls->records.bytes);
    free(tls->messages.bytes);
    free(tls->certificates.bytes);
    free(tls->request.bytes);
    free(tls);
}

// With the name that the server is asked for, or null. Returns 0 if the system
// has no TLS.
int64_t zjar_tls_open(const struct array *name) {
    if (!find_tls()) return 0;
    struct tls *tls = calloc(1, sizeof *tls);
    if (tls == NULL) out_of_memory();
    // A client, with a stream. It stops when it has the certificates of the
    // server, and when that asks for the client's. Like Java, it takes no
    // version before TLS 1.2, which is 8.
    tls->context = tls_calls.SSLCreateContext(NULL, 1, 0);
    bool good = tls->context != NULL && tls_calls.SSLSetIOFuncs(tls->context, tls_reads, tls_writes) == 0 && tls_calls.SSLSetConnection(tls->context, tls) == 0
        && tls_calls.SSLSetSessionOption(tls->context, 0, 1) == 0 && tls_calls.SSLSetSessionOption(tls->context, 1, 1) == 0
        && tls_calls.SSLSetProtocolVersionMin(tls->context, 8) == 0;
    if (good && name != NULL) {
        char *text = path_of(name);
        good = tls_calls.SSLSetPeerDomainName(tls->context, text, strlen(text)) == 0;
        free(text);
    }
    if (good) return (int64_t)tls;
    zjar_tls_free((int64_t)tls);
    return 0;
}

int32_t zjar_tls_handshake(int64_t handle) {
    return tls_calls.SSLHandshake(((struct tls *)handle)->context);
}

// What came from the server, or its end with a count of -1.
void zjar_tls_feed(int64_t handle, const struct array *bytes, int32_t count) {
    struct tls *tls = (struct tls *)handle;
    if (count < 0) {
        tls->ended = true;
        return;
    }
    put_in(&tls->in, bytes->elements, (size_t)count);
    if (tls->is_said) return;
    put_in(&tls->records, bytes->elements, (size_t)count);
    find_messages(tls);
}

// What the server must get. Returns 0 if that is all.
int32_t zjar_tls_take(int64_t handle, struct array *bytes) {
    return (int32_t)take_from(&((struct tls *)handle)->out, bytes->elements, (size_t)bytes->length);
}

int32_t zjar_tls_read(int64_t handle, struct array *bytes, int32_t offset, int32_t count) {
    size_t size = 0;
    status result = tls_calls.SSLRead(((struct tls *)handle)->context, bytes->elements + offset, (size_t)count, &size);
    return size > 0 ? (int32_t)size : result;
}

int32_t zjar_tls_write(int64_t handle, const struct array *bytes, int32_t offset, int32_t count) {
    size_t size = 0;
    return tls_calls.SSLWrite(((struct tls *)handle)->context, bytes->elements + offset, (size_t)count, &size);
}

// Tells the server that nothing more comes.
void zjar_tls_end(int64_t handle) {
    tls_calls.SSLClose(((struct tls *)handle)->context);
}

int32_t zjar_tls_suite(int64_t handle) {
    uint16_t suite = 0;
    return tls_calls.SSLGetNegotiatedCipher(((struct tls *)handle)->context, &suite) == 0 ? suite : 0;
}

// The certificate with that number, as the server sent them. Returns its size, or 0.
int32_t zjar_tls_certificate(int64_t handle, int32_t number, struct array *bytes) {
    const struct buffer *all = &((struct tls *)handle)->certificates;
    for (size_t at = 0; at + 3 <= all->end;) {
        size_t size = size_at(all, at, 3);
        at += 3;
        if (size > all->end - at) break;
        if (number-- == 0) {
            if (size <= (size_t)bytes->length) memcpy(bytes->elements, all->bytes + at, size);
            return (int32_t)size;
        }
        at += size;
    }
    return 0;
}

// Steps over the tag and the size of a value of DER. Returns its size.
static long der_content(const unsigned char **at) {
    long size = (*at)[1];
    int more = size < 0x80 ? 0 : (int)(size - 0x80);
    if (more > 0) size = 0;
    for (int i = 0; i < more; i++) size = size << 8 | (*at)[2 + i];
    *at += 2 + more;
    return size;
}

static cf data_of(const struct array *bytes) {
    return tls_calls.CFDataCreate(NULL, bytes->elements, bytes->length);
}

// Asks the system about certificates for TLS, and for the name if it is not
// null. Returns 0 or the number of the error.
static int32_t trusts(cf trust, bool is_server, const struct array *name) {
    cf text = NULL, error = NULL;
    int32_t result = tls_unavailable;
    if (name != NULL) {
        char *of = path_of(name);
        text = tls_calls.CFStringCreateWithCString(NULL, of, 0x08000100); // UTF-8
        free(of);
        if (text == NULL) return result;
    }
    cf policy = tls_calls.SecPolicyCreateSSL(is_server, text);
    if (policy != NULL && tls_calls.SecTrustSetPolicies(trust, policy) == 0) {
        // It can ask other servers.
        struct thread *self = leave_turn();
        bool trusted = tls_calls.SecTrustEvaluateWithError(trust, &error);
        enter_turn(self);
        long code = error == NULL ? 0 : tls_calls.CFErrorGetCode(error);
        result = trusted ? 0 : code == 0 ? tls_unavailable : (int32_t)code;
    }
    if (error != NULL) tls_calls.CFRelease(error);
    if (policy != NULL) tls_calls.CFRelease(policy);
    if (text != NULL) tls_calls.CFRelease(text);
    return result;
}

// Whether the system trusts the certificates of the server.
int32_t zjar_tls_check(int64_t handle, const struct array *name) {
    cf trust = NULL;
    if (tls_calls.SSLCopyPeerTrust(((struct tls *)handle)->context, &trust) != 0 || trust == NULL) return tls_unavailable;
    int32_t result = trusts(trust, true, name);
    tls_calls.CFRelease(trust);
    return result;
}

// The certificates in a DER sequence that zjar made itself, as an array. The
// first one goes with its private key if there is one. Returns null if the
// system does not take them.
static cf certificates_of(const struct array *chain, cf key) {
    cf all = tls_calls.CFArrayCreateMutable(NULL, 0, tls_calls.kCFTypeArrayCallBacks);
    const unsigned char *at = (const unsigned char *)chain->elements, *end = at + chain->length;
    der_content(&at);
    while (all != NULL && at < end) {
        const unsigned char *start = at;
        long size = der_content(&at);
        at += size;
        cf data = tls_calls.CFDataCreate(NULL, start, at - start);
        cf one = data == NULL ? NULL : tls_calls.SecCertificateCreateWithData(NULL, data);
        if (data != NULL) tls_calls.CFRelease(data);
        if (one != NULL && key != NULL) {
            cf both = tls_calls.SecIdentityCreate(NULL, one, key);
            tls_calls.CFRelease(one);
            one = both;
            key = NULL;
        }
        if (one == NULL) {
            tls_calls.CFRelease(all);
            return NULL;
        }
        tls_calls.CFArrayAppendValue(all, one);
        tls_calls.CFRelease(one);
    }
    return all;
}

static cf key_of(const struct array *bytes, bool is_rsa, bool is_private) {
    const cf names[] = {*(const cf *)tls_calls.kSecAttrKeyType, *(const cf *)tls_calls.kSecAttrKeyClass};
    const cf values[] = {*(const cf *)(is_rsa ? tls_calls.kSecAttrKeyTypeRSA : tls_calls.kSecAttrKeyTypeECSECPrimeRandom), *(const cf *)(is_private ? tls_calls.kSecAttrKeyClassPrivate : tls_calls.kSecAttrKeyClassPublic)};
    cf attributes = tls_calls.CFDictionaryCreate(NULL, names, values, 2, tls_calls.kCFTypeDictionaryKeyCallBacks, tls_calls.kCFTypeDictionaryValueCallBacks);
    cf data = data_of(bytes);
    cf made = attributes == NULL || data == NULL ? NULL : tls_calls.SecKeyCreateWithData(data, attributes, NULL);
    if (data != NULL) tls_calls.CFRelease(data);
    if (attributes != NULL) tls_calls.CFRelease(attributes);
    return made;
}

// How the server asked who the client is, if there is room. Returns its size, or 0.
int32_t zjar_tls_request(int64_t handle, struct array *bytes) {
    const struct buffer *request = &((struct tls *)handle)->request;
    if (request->end <= (size_t)bytes->length && request->end > 0) memcpy(bytes->elements, request->bytes, request->end);
    return (int32_t)request->end;
}

// Says who the client is, with the certificates in a DER sequence and the
// private key of the first one. Returns 0 or an error.
int32_t zjar_tls_identify(int64_t handle, const struct array *chain, const struct array *bytes, int32_t is_rsa) {
    int32_t result = tls_unavailable;
    cf key = key_of(bytes, is_rsa != 0, true), all = key == NULL ? NULL : certificates_of(chain, key);
    if (all != NULL) {
        result = tls_calls.SSLSetCertificate(((struct tls *)handle)->context, all);
        tls_calls.CFRelease(all);
    }
    if (key != NULL) tls_calls.CFRelease(key);
    return result;
}

// Whether the system trusts these certificates, which are in a DER sequence
// that zjar made itself.
int32_t zjar_tls_trusts(const struct array *chain, int32_t is_server) {
    if (!find_tls()) return tls_unavailable;
    int32_t result = tls_unavailable;
    cf trust = NULL, policy = tls_calls.SecPolicyCreateSSL(is_server != 0, NULL), all = certificates_of(chain, NULL);
    if (policy != NULL && all != NULL && tls_calls.SecTrustCreateWithCertificates(all, policy, &trust) == 0) result = trusts(trust, is_server != 0, NULL);
    if (trust != NULL) tls_calls.CFRelease(trust);
    if (all != NULL) tls_calls.CFRelease(all);
    if (policy != NULL) tls_calls.CFRelease(policy);
    return result;
}

// Writes the authorities that the system trusts as a DER sequence if there is
// room. Returns its size.
int32_t zjar_tls_roots(struct array *bytes) {
    cf all = NULL;
    long size = 0;
    if (find_tls() && tls_calls.SecTrustCopyAnchorCertificates(&all) != 0) all = NULL;
    for (int pass = 0; pass < 2; pass++) {
        unsigned char *at = (unsigned char *)bytes->elements;
        if (pass == 1) {
            if (bytes->length != size + 6) break;
            const unsigned char head[] = {0x30, 0x84, (unsigned char)(size >> 24), (unsigned char)(size >> 16), (unsigned char)(size >> 8), (unsigned char)size};
            memcpy(at, head, sizeof head);
            at += sizeof head;
        }
        for (long i = 0, count = all == NULL ? 0 : tls_calls.CFArrayGetCount(all); i < count; i++) {
            cf data = tls_calls.SecCertificateCopyData(tls_calls.CFArrayGetValueAtIndex(all, i));
            if (data == NULL) continue;
            long length = tls_calls.CFDataGetLength(data);
            if (pass == 0) size += length;
            else memcpy(at, tls_calls.CFDataGetBytePtr(data), (size_t)length), at += length;
            tls_calls.CFRelease(data);
        }
    }
    if (all != NULL) tls_calls.CFRelease(all);
    return (int32_t)size + 6;
}

// Whether the public key made the signature of the bytes. The algorithm is the
// end of a constant's name in the Security framework. Returns 1 or 0, or -1 if
// the system does not know the algorithm or cannot use the key.
int32_t zjar_tls_verify(int32_t is_rsa, const struct array *key, const struct array *algorithm, const struct array *bytes, const struct array *signature) {
    if (!find_tls()) return -1;
    char *text = path_of(algorithm), name[128];
    snprintf(name, sizeof name, "kSecKeyAlgorithm%s", text);
    free(text);
    const cf *how = dlsym(RTLD_DEFAULT, name);
    if (how == NULL) return -1;
    int32_t result = -1;
    cf made = key_of(key, is_rsa != 0, false), what = data_of(bytes), by = data_of(signature);
    if (made != NULL && what != NULL && by != NULL) result = tls_calls.SecKeyVerifySignature(made, *how, what, by, NULL);
    if (by != NULL) tls_calls.CFRelease(by);
    if (what != NULL) tls_calls.CFRelease(what);
    if (made != NULL) tls_calls.CFRelease(made);
    return result;
}

// Copies what the system made, and releases it. Returns its size, or -1 if
// there is nothing or no room.
static int32_t taken(cf data, struct array *to) {
    if (data == NULL) return -1;
    long size = tls_calls.CFDataGetLength(data);
    if (size <= to->length) memcpy(to->elements, tls_calls.CFDataGetBytePtr(data), (size_t)size);
    else size = -1;
    tls_calls.CFRelease(data);
    return (int32_t)size;
}

// The power of a block that is all of RSA. Both forms of a key are those of
// PKCS #1. Returns the size, or -1 if the system does not take the key or the
// block.
int32_t zjar_tls_raw(int32_t is_private, const struct array *key, const struct array *block, struct array *result) {
    if (!find_tls()) return -1;
    cf made = key_of(key, true, is_private != 0), what = data_of(block), by = NULL;
    if (made != NULL && what != NULL) {
        by = is_private != 0 ? tls_calls.SecKeyCreateSignature(made, *(const cf *)tls_calls.kSecKeyAlgorithmRSASignatureRaw, what, NULL)
                             : tls_calls.SecKeyCreateEncryptedData(made, *(const cf *)tls_calls.kSecKeyAlgorithmRSAEncryptionRaw, what, NULL);
    }
    if (what != NULL) tls_calls.CFRelease(what);
    if (made != NULL) tls_calls.CFRelease(made);
    return taken(by, result);
}

// Signs a digest with a key of a curve, which is a point and the number after
// it. Returns the size of the signature, or -1 if the system does not take the
// key.
int32_t zjar_tls_sign(const struct array *key, const struct array *digest, struct array *signature) {
    if (!find_tls()) return -1;
    cf made = key_of(key, false, true), what = data_of(digest), by = NULL;
    if (made != NULL && what != NULL) by = tls_calls.SecKeyCreateSignature(made, *(const cf *)tls_calls.kSecKeyAlgorithmECDSASignatureDigestX962, what, NULL);
    if (what != NULL) tls_calls.CFRelease(what);
    if (made != NULL) tls_calls.CFRelease(made);
    return taken(by, signature);
}

// What two keys of a curve have in common. Returns its size, or -1 if the system
// does not take the keys.
int32_t zjar_tls_agree(const struct array *key, const struct array *other, struct array *secret) {
    if (!find_tls()) return -1;
    cf mine = key_of(key, false, true), its = key_of(other, false, false), by = NULL;
    cf none = tls_calls.CFDictionaryCreate(NULL, NULL, NULL, 0, tls_calls.kCFTypeDictionaryKeyCallBacks, tls_calls.kCFTypeDictionaryValueCallBacks);
    if (mine != NULL && its != NULL && none != NULL) by = tls_calls.SecKeyCopyKeyExchangeResult(mine, *(const cf *)tls_calls.kSecKeyAlgorithmECDHKeyExchangeStandard, its, none, NULL);
    if (none != NULL) tls_calls.CFRelease(none);
    if (its != NULL) tls_calls.CFRelease(its);
    if (mine != NULL) tls_calls.CFRelease(mine);
    return taken(by, secret);
}

// Makes a private key. Returns its size, or -1 if the system makes none of this
// size.
int32_t zjar_tls_make(int32_t is_rsa, int32_t bits, struct array *key) {
    if (!find_tls()) return -1;
    cf made = NULL, data = NULL, size = tls_calls.CFNumberCreate(NULL, 3, &bits); // An int32_t.
    if (size == NULL) return -1;
    const cf names[] = {*(const cf *)tls_calls.kSecAttrKeyType, *(const cf *)tls_calls.kSecAttrKeySizeInBits};
    const cf values[] = {*(const cf *)(is_rsa != 0 ? tls_calls.kSecAttrKeyTypeRSA : tls_calls.kSecAttrKeyTypeECSECPrimeRandom), size};
    cf attributes = tls_calls.CFDictionaryCreate(NULL, names, values, 2, tls_calls.kCFTypeDictionaryKeyCallBacks, tls_calls.kCFTypeDictionaryValueCallBacks);
    // That of a long key takes seconds.
    struct thread *self = leave_turn();
    if (attributes != NULL) made = tls_calls.SecKeyCreateRandomKey(attributes, NULL);
    if (made != NULL) data = tls_calls.SecKeyCopyExternalRepresentation(made, NULL);
    enter_turn(self);
    if (made != NULL) tls_calls.CFRelease(made);
    if (attributes != NULL) tls_calls.CFRelease(attributes);
    tls_calls.CFRelease(size);
    return taken(data, key);
}

// CommonCrypto, which is in libSystem.
int CCKeyDerivationPBKDF(uint32_t, const char *, size_t, const uint8_t *, size_t, uint32_t, unsigned, uint8_t *, size_t);
void CCHmac(uint32_t, const void *, size_t, const void *, size_t, void *);
int32_t CCCryptorCreateWithMode(uint32_t, uint32_t, uint32_t, uint32_t, const void *, const void *, size_t, const void *, size_t, int, uint32_t, void **);
int32_t CCCryptorUpdate(void *, const void *, size_t, void *, size_t, size_t *);
int32_t CCCryptorRelease(void *);
int32_t CCCrypt(uint32_t, uint32_t, uint32_t, const void *, size_t, const void *, const void *, size_t, void *, size_t, size_t *);

// A key from a password (PBKDF2). The kind of the digest is that of CommonCrypto.
int32_t zjar_tls_derive(int32_t kind, const struct array *password, const struct array *salt, int32_t rounds, struct array *key) {
    return CCKeyDerivationPBKDF(2, password->elements, (size_t)password->length, (const uint8_t *)salt->elements, (size_t)salt->length, (uint32_t)kind, (unsigned)rounds, (uint8_t *)key->elements, (size_t)key->length);
}

void zjar_tls_mac(int32_t kind, const struct array *key, const struct array *bytes, struct array *mac) {
    CCHmac((uint32_t)kind, key->elements, (size_t)key->length, bytes->elements, (size_t)bytes->length, mac->elements);
}

// Encrypts or decrypts whole blocks, which are chained if there is something
// before the first one. Returns 0 or an error. The kind of the cipher is that
// of CommonCrypto.
int32_t zjar_tls_blocks(int32_t kind, int32_t encrypt, const struct array *key, const struct array *first, const struct array *bytes, int32_t at, int32_t count, struct array *result) {
    size_t size = 0;
    return CCCrypt(encrypt == 0, (uint32_t)kind, first == NULL ? 2 : 0, key->elements, (size_t)key->length, first == NULL ? NULL : first->elements, bytes->elements + at, (size_t)count, result->elements, (size_t)result->length, &size);
}

// Encrypts or decrypts with AES and a counter, of whose first block some bytes
// are used already. Returns 0 or an error.
int32_t zjar_tls_count(const struct array *key, const struct array *counter, int32_t used, const struct array *bytes, int32_t at, int32_t count, struct array *result, int32_t to) {
    uint8_t next[16];
    memcpy(next, counter->elements, sizeof next);
    // That of the system does not carry from the last 8 bytes to the first ones.
    uint64_t blocks = 0;
    for (int i = 8; i < 16; i++) blocks = blocks << 8 | next[i];
    blocks = 0 - blocks;
    while (count > 0) {
        void *cipher = NULL;
        size_t size = 0;
        char block[16] = {0};
        const int32_t part = blocks != 0 && blocks <= INT32_MAX / 16 && (int32_t)blocks * 16 - used < count ? (int32_t)blocks * 16 - used : count;
        // Its mode is a counter of the whole block, with the highest byte first.
        int32_t error = CCCryptorCreateWithMode(0, 4, 0, 0, next, key->elements, (size_t)key->length, NULL, 0, 0, 2, &cipher);
        if (error != 0) return error;
        if (used > 0) error = CCCryptorUpdate(cipher, block, (size_t)used, block, sizeof block, &size);
        if (error == 0) error = CCCryptorUpdate(cipher, bytes->elements + at, (size_t)part, result->elements + to, (size_t)(result->length - to), &size);
        CCCryptorRelease(cipher);
        if (error != 0) return error;
        memset(next + 8, 0, 8);
        for (int i = 7; i >= 0 && ++next[i] == 0; i--) {}
        at += part;
        to += part;
        count -= part;
        used = 0;
        blocks = 0;
    }
    return 0;
}

// Adds bytes to the hash of GCM (NIST SP 800-38D), with zeros up to a whole
// block. With the bits of each byte turned round, the bit i of the 128 is the
// factor of x^i, and x^128 is x^7 + x^2 + x + 1.
void zjar_tls_hash(const struct array *key, struct array *hash, const struct array *bytes, int32_t at, int32_t count) {
    const uint64x2_t by = vreinterpretq_u64_u8(vrbitq_u8(vld1q_u8((const uint8_t *)key->elements)));
    const poly64_t low = (poly64_t)vgetq_lane_u64(by, 0), high = (poly64_t)vgetq_lane_u64(by, 1);
    uint8x16_t sum = vrbitq_u8(vld1q_u8((const uint8_t *)hash->elements));
    while (count > 0) {
        uint8_t block[16] = {0};
        memcpy(block, bytes->elements + at, count < 16 ? (size_t)count : 16);
        const uint64x2_t of = vreinterpretq_u64_u8(veorq_u8(sum, vrbitq_u8(vld1q_u8(block))));
        const poly64_t one = (poly64_t)vgetq_lane_u64(of, 0), two = (poly64_t)vgetq_lane_u64(of, 1);
        const uint64x2_t start = vreinterpretq_u64_p128(vmull_p64(one, low)), end = vreinterpretq_u64_p128(vmull_p64(two, high));
        const uint64x2_t middle = veorq_u64(vreinterpretq_u64_p128(vmull_p64(one, high)), vreinterpretq_u64_p128(vmull_p64(two, low)));
        uint64_t part[4] = {vgetq_lane_u64(start, 0), vgetq_lane_u64(start, 1) ^ vgetq_lane_u64(middle, 0), vgetq_lane_u64(end, 0) ^ vgetq_lane_u64(middle, 1), vgetq_lane_u64(end, 1)};
        for (int i = 3; i > 1; i--) {
            const uint64x2_t folded = vreinterpretq_u64_p128(vmull_p64((poly64_t)part[i], 0x87));
            part[i - 1] ^= vgetq_lane_u64(folded, 1);
            part[i - 2] ^= vgetq_lane_u64(folded, 0);
        }
        sum = vreinterpretq_u8_u64(vcombine_u64(vcreate_u64(part[0]), vcreate_u64(part[1])));
        at += 16;
        count -= 16;
    }
    vst1q_u8((uint8_t *)hash->elements, vrbitq_u8(sum));
}
