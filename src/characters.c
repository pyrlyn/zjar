// The classes of characters and their cases, for `Character` and `String`.
// runtime.c includes this file only for a program that calls something here.
// scripts/CharacterTables.java makes the tables.

struct kind {
    // As `Character.getType` and `Character.getDirectionality` number them.
    uint8_t type;
    int8_t direction;
    uint8_t flags;
    int32_t upper, lower, title;
};
struct run { int32_t first, value; };
struct capital { uint16_t character, units[3]; };

#include "character_tables.h"

enum { MIRRORED = 1, ALPHABETIC = 2, IDEOGRAPHIC = 4, UPPER = 8, LOWER = 16 };
// The types that the code below names.
enum {
    TITLECASE_LETTER = 3, OTHER_LETTER = 5, NON_SPACING_MARK = 6, ENCLOSING_MARK = 7, COMBINING_SPACING_MARK = 8,
    DECIMAL_DIGIT_NUMBER = 9, LETTER_NUMBER = 10, OTHER_NUMBER = 11, SPACE_SEPARATOR = 12, PARAGRAPH_SEPARATOR = 14,
    FORMAT = 16, DASH_PUNCTUATION = 20, CONNECTOR_PUNCTUATION = 23, CURRENCY_SYMBOL = 26,
};
enum { SIGMA = 0x3A3, FINAL_SIGMA = 0x3C2, DOTTED_I = 0x130 };

static const struct run *run_of(const struct run *all, size_t count, int32_t character) {
    size_t low = 0;
    while (count > 1) {
        size_t half = count / 2;
        if (all[low + half].first <= character) low += half;
        count -= half;
    }
    return all + low;
}

static const struct kind *kind_of(int32_t character) {
    // The last run is of no characters, and a number that is none is in it.
    return kinds + run_of(runs, sizeof runs / sizeof *runs, character < 0 ? 0x10FFFF : character)->value;
}

static bool is_letter(int32_t type) {
    return type >= 1 && type <= OTHER_LETTER;
}

static bool is_mark(int32_t type) {
    return type == NON_SPACING_MARK || type == COMBINING_SPACING_MARK;
}

int32_t zjar_character_type(int32_t character) {
    return kind_of(character)->type;
}

int32_t zjar_character_direction(int32_t character) {
    return kind_of(character)->direction;
}

int32_t zjar_character_is_defined(int32_t character) {
    return kind_of(character)->type != 0;
}

int32_t zjar_character_is_letter(int32_t character) {
    return is_letter(kind_of(character)->type);
}

int32_t zjar_character_is_letter_or_digit(int32_t character) {
    int32_t type = kind_of(character)->type;
    return is_letter(type) || type == DECIMAL_DIGIT_NUMBER;
}

int32_t zjar_character_is_title(int32_t character) {
    return kind_of(character)->type == TITLECASE_LETTER;
}

int32_t zjar_character_is_space(int32_t character) {
    int32_t type = kind_of(character)->type;
    return type >= SPACE_SEPARATOR && type <= PARAGRAPH_SEPARATOR;
}

int32_t zjar_character_is_mirrored(int32_t character) {
    return (kind_of(character)->flags & MIRRORED) != 0;
}

int32_t zjar_character_is_alphabetic(int32_t character) {
    return (kind_of(character)->flags & ALPHABETIC) != 0;
}

int32_t zjar_character_is_ideographic(int32_t character) {
    return (kind_of(character)->flags & IDEOGRAPHIC) != 0;
}

int32_t zjar_character_is_upper(int32_t character) {
    return (kind_of(character)->flags & UPPER) != 0;
}

int32_t zjar_character_is_lower(int32_t character) {
    return (kind_of(character)->flags & LOWER) != 0;
}

int32_t zjar_character_is_control(int32_t character) {
    return (character >= 0 && character < 0x20) || (character >= 0x7F && character < 0xA0);
}

int32_t zjar_character_is_ignorable(int32_t character) {
    return kind_of(character)->type == FORMAT || (zjar_character_is_control(character) && !zjar_is_space(character));
}

int32_t zjar_character_starts_java(int32_t character) {
    int32_t type = kind_of(character)->type;
    return is_letter(type) || type == LETTER_NUMBER || type == CONNECTOR_PUNCTUATION || type == CURRENCY_SYMBOL;
}

int32_t zjar_character_continues_java(int32_t character) {
    int32_t type = kind_of(character)->type;
    return zjar_character_starts_java(character) || type == DECIMAL_DIGIT_NUMBER || is_mark(type) || zjar_character_is_ignorable(character);
}

// Other_ID_Start of Unicode, after the letters.
int32_t zjar_character_starts_identifier(int32_t character) {
    int32_t type = kind_of(character)->type;
    return is_letter(type) || type == LETTER_NUMBER || character == 0x1885 || character == 0x1886 || character == 0x2118
        || character == 0x212E || character == 0x309B || character == 0x309C;
}

// Other_ID_Continue of Unicode is in the last line.
int32_t zjar_character_continues_identifier(int32_t character) {
    int32_t type = kind_of(character)->type;
    return zjar_character_starts_identifier(character) || type == CONNECTOR_PUNCTUATION || type == DECIMAL_DIGIT_NUMBER
        || is_mark(type) || zjar_character_is_ignorable(character)
        || character == 0xB7 || character == 0x387 || (character >= 0x1369 && character <= 0x1371) || character == 0x19DA;
}

int32_t zjar_character_upper(int32_t character) {
    return character + kind_of(character)->upper;
}

int32_t zjar_character_lower(int32_t character) {
    return character + kind_of(character)->lower;
}

int32_t zjar_character_title(int32_t character) {
    return character + kind_of(character)->title;
}

int32_t zjar_character_value(int32_t character) {
    // The first run and the last have -1, for the numbers beyond them too.
    const struct run *run = run_of(values, sizeof values / sizeof *values, character);
    return run->value < 0 ? run->value : run->value + (character - run->first);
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

static int32_t character_before(const uint16_t *units, int32_t at) {
    return is_low(units[at - 1]) && at > 1 && is_high(units[at - 2]) ? both_of(units[at - 2], units[at - 1]) : units[at - 1];
}

static int32_t size_of(int32_t character) {
    return character > 0xFFFF ? 2 : 1;
}

static void put_character(struct text *text, int32_t character) {
    uint16_t units[2] = {(uint16_t)character};
    if (character > 0xFFFF) {
        units[0] = (uint16_t)(0xD7C0 + (character >> 10));
        units[1] = (uint16_t)(0xDC00 | (character & 0x3FF));
    }
    put(text, units, (size_t)size_of(character));
}

// ---- Which sigma ends a word ----
//
// Java writes a final sigma after a letter with a case, if none follows, in
// the same word as `java.text.BreakIterator` of Java 17 finds it.

// A mark follows a letter or a number. Java skips a format. A danda ends the
// letters, and only a number can follow it.
enum role { BREAK, LETTER, NUMBER, MARK, SKIPPED, BETWEEN, DANDA };

static enum role role_of(int32_t character) {
    // Java has none of the letters of Chinese and Japanese in such a word.
    if (character == 0x3005 || (character >= 0x3041 && character <= 0x3094) || character == 0x309D || character == 0x309E
        || (character >= 0x30A1 && character <= 0x30FA) || (character >= 0x30FC && character <= 0x30FE)
        || (character >= 0x4E00 && character <= 0x9FA5) || (character >= 0xF900 && character <= 0xFA2D)) return BREAK;
    int32_t type = kind_of(character)->type;
    if (is_letter(type) || type == COMBINING_SPACING_MARK) return LETTER;
    if (type >= DECIMAL_DIGIT_NUMBER && type <= OTHER_NUMBER) return NUMBER;
    switch (character) {
        case 0xAD: case 0x2027: case '"': case '\'': case '.': case ',': case 0x66B: return BETWEEN;
        case 0x964: case 0x965: return DANDA;
        // These formats end a word in Java 17.
        case 0x110BD: case 0x110CD: case 0x13438: case 0x1BCA3: case 0x1D17A: case 0xE0001: case 0xE007F: return BREAK;
    }
    if (type == DASH_PUNCTUATION || type == CONNECTOR_PUNCTUATION) return BETWEEN;
    // Java has these places without a character among the letters.
    if (type == 0 && ((character >= 0x18CD6 && character <= 0x18CFF) || (character >= 0x2A6DE && character <= 0x2A6FF)
        || (character >= 0x2B735 && character <= 0x2B73F) || character == 0x2B81E || character == 0x2B81F
        || (character >= 0x2CEA2 && character <= 0x2CEAF) || (character >= 0x2FA1E && character <= 0x2FFFF))) return LETTER;
    if (type == FORMAT) return SKIPPED;
    return type == NON_SPACING_MARK || type == ENCLOSING_MARK ? MARK : BREAK;
}

// Whether the character is inside a word between two letters or two numbers.
static bool joins(int32_t character, enum role role) {
    bool number = character == ',' || character == 0x66B;
    return role == NUMBER ? number || character == '"' || character == '\'' || character == '.' : !number;
}

static bool has_case(int32_t character) {
    int32_t type = kind_of(character)->type;
    return (type >= 1 && type <= TITLECASE_LETTER) || (character >= 0x2B0 && character <= 0x2B8) || character == 0x2C0
        || character == 0x2C1 || (character >= 0x2E0 && character <= 0x2E4) || character == 0x345 || character == 0x37A
        || (character >= 0x1D2C && character <= 0x1D61) || (character >= 0x2160 && character <= 0x217F);
}

// Whether a letter with a case is in the word of the letter at this index,
// before it or after it. Java 17 takes the place after a pair for the end of a
// word, but not after one that starts the string, so what is beyond counts only
// for whether the rest is one word.
static bool has_case_beside(const uint16_t *units, int32_t at, int32_t end, bool after) {
    // The last letter or number, and the last of the others since then.
    enum role last = LETTER, since = SKIPPED;
    bool found = false, closed = false;
    for (int32_t i = after ? at + 1 : at; after ? i < end : i > 0;) {
        int32_t character = after ? character_at(units, i, end) : character_before(units, i);
        bool pair = character > 0xFFFF;
        i += after ? size_of(character) : -size_of(character);
        if (pair && !after && i > 0) closed = true;
        found |= !closed && has_case(character);
        if (pair && after) closed = true;
        enum role role = role_of(character);
        bool joined = since == BETWEEN || since == DANDA;
        switch (role) {
            case SKIPPED: continue;
            case BREAK: return false;
            case MARK:
                if (after && joined) return false;
                if (after && found) return true;
                if (!joined) since = MARK;
                continue;
            case BETWEEN:
                if (joined || (since == MARK && !after) || !joins(character, last)) return false;
                since = BETWEEN;
                continue;
            case DANDA:
                if (joined || (since == MARK && !after) || last != (after ? LETTER : NUMBER)) return false;
                since = DANDA;
                continue;
            case LETTER: case NUMBER:
                if (since == BETWEEN && role != last) return false;
                if (since == DANDA && role == last) return false;
                if (found || closed) return found;
                last = role;
                since = SKIPPED;
        }
    }
    return false;
}

// ---- Strings ----

static const struct capital *capital_of(int32_t character) {
    size_t low = 0, count = sizeof capitals / sizeof *capitals;
    while (count > 1) {
        size_t half = count / 2;
        if (capitals[low + half].character <= character) low += half;
        count -= half;
    }
    return capitals[low].character == character ? capitals + low : NULL;
}

// Java returns the string itself only if it has no surrogates either, and in
// upper case no capital I with a dot, which stays as it is.
static bool stays(const struct array *string, bool upper) {
    for (int32_t i = 0; i < string->length; i++) {
        int32_t unit = units_of(string)[i];
        if (unit < 0x80) {
            if (upper ? unit >= 'a' && unit <= 'z' : unit >= 'A' && unit <= 'Z') return false;
        } else if (is_high(unit) || is_low(unit) || unit == DOTTED_I || (upper ? zjar_character_upper(unit) != unit || capital_of(unit) != NULL : zjar_character_lower(unit) != unit)) {
            return false;
        }
    }
    return true;
}

struct array *zjar_character_upper_string(struct array *string) {
    if (stays(string, true)) return kept(string);
    const uint16_t *units = units_of(string);
    struct text text = {0};
    for (int32_t i = 0; i < string->length;) {
        int32_t character = character_at(units, i, string->length);
        i += size_of(character);
        const struct capital *capital = character < 0x80 ? NULL : capital_of(character);
        if (capital == NULL) {
            put_character(&text, zjar_character_upper(character));
        } else {
            put(&text, capital->units, capital->units[2] != 0 ? 3 : capital->units[1] != 0 ? 2 : 1);
        }
    }
    return string_of(&text);
}

struct array *zjar_character_lower_string(struct array *string) {
    if (stays(string, false)) return kept(string);
    const uint16_t *units = units_of(string);
    struct text text = {0};
    for (int32_t i = 0; i < string->length;) {
        int32_t character = character_at(units, i, string->length);
        if (character == SIGMA && has_case_beside(units, i, string->length, false) && !has_case_beside(units, i, string->length, true)) {
            put_character(&text, FINAL_SIGMA);
        } else {
            put_character(&text, zjar_character_lower(character));
            // The dot stays, as an accent of its own.
            if (character == DOTTED_I) put_character(&text, 0x307);
        }
        i += size_of(character);
    }
    return string_of(&text);
}

static int32_t compare_characters(int32_t a, int32_t b) {
    a = zjar_character_upper(a);
    b = zjar_character_upper(b);
    return a == b ? 0 : zjar_character_lower(a) - zjar_character_lower(b);
}

// The whole character that has this unit. As in Java, the index moves to the
// second half from the first, though in the other string it may not move.
static int32_t whole_character(const uint16_t *units, int32_t *at, int32_t begin, int32_t end) {
    int32_t i = *at;
    if (is_low(units[i]) && i > begin && is_high(units[i - 1])) return both_of(units[i - 1], units[i]);
    int32_t character = character_at(units, i, end);
    *at += size_of(character) - 1;
    return character;
}

static bool is_latin(const uint16_t *units, int32_t begin, int32_t end) {
    while (begin < end && units[begin] <= 0xFF) begin++;
    return begin == end;
}

static int32_t compare_parts(const uint16_t *a, int32_t a_begin, int32_t a_end, const uint16_t *b, int32_t b_begin, int32_t b_end) {
    for (int32_t i = a_begin, j = b_begin; i < a_end && j < b_end; i++, j++) {
        int32_t in_a = a[i], in_b = b[j];
        if (in_a == in_b) continue;
        int32_t difference = compare_characters(whole_character(a, &i, a_begin, a_end), whole_character(b, &j, b_begin, b_end));
        if (difference == 0) continue;
        // Java has no pairs in a comparison with a string of Latin-1.
        return is_latin(a, a_begin, a_end) || is_latin(b, b_begin, b_end) ? compare_characters(in_a, in_b) : difference;
    }
    return (a_end - a_begin) - (b_end - b_begin);
}

int32_t zjar_character_compare_strings(const struct array *a, const struct array *b) {
    return compare_parts(units_of(a), 0, a->length, units_of(b), 0, b->length);
}

int32_t zjar_character_same_strings(const struct array *a, const struct array *b) {
    return b != NULL && a->length == b->length && zjar_character_compare_strings(a, b) == 0;
}

int32_t zjar_character_inside(const struct array *string, int32_t at, int32_t from, int32_t length) {
    return at >= 0 && from >= 0 && at <= (int64_t)string->length - length;
}

int32_t zjar_character_matches(const struct array *string, int32_t at, const struct array *other, int32_t from, int32_t length) {
    if (from > (int64_t)other->length - length) return 0;
    return compare_parts(units_of(string), at, at + length, units_of(other), from, from + length) == 0;
}
