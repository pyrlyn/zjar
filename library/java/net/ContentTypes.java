package java.net;

import java.io.IOException;
import java.io.InputStream;

/** The types of contents that Java knows, by the end of a name or by the first bytes. */
final class ContentTypes implements FileNameMap {
    static final FileNameMap MAP = new ContentTypes();

    private static final int[] XML = {'<', '?', 'x'};

    private ContentTypes() {}

    public String getContentTypeFor(String fname) {
        int end = fname.lastIndexOf('#');
        // Java takes the character before the mark away too, but nothing for one in front.
        String name = end > 0 ? fname.substring(0, end - 1) : fname;
        int dot = name.lastIndexOf('.');
        if (dot < 0 || name.lastIndexOf('/') > dot) return null;
        return ofEnd(name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT));
    }

    private static String ofEnd(String end) {
        return switch (end) {
            case "bz2" -> "application/bz2";
            case "gz" -> "application/gzip";
            case "jar" -> "application/java-archive";
            case "json" -> "application/json";
            case "doc" -> "application/msword";
            case "a", "o", "z", "arc", "bin", "exe", "hqx", "dump", "saveme" -> "application/octet-stream";
            case "oda" -> "application/oda";
            case "pdf" -> "application/pdf";
            case "ai", "ps", "eps" -> "application/postscript";
            case "rtf" -> "application/rtf";
            case "xls" -> "application/vnd.ms-excel";
            case "ppt" -> "application/vnd.ms-powerpoint";
            case "odp" -> "application/vnd.oasis.opendocument.presentation";
            case "ods" -> "application/vnd.oasis.opendocument.spreadsheet";
            case "odt" -> "application/vnd.oasis.opendocument.text";
            case "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            case "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "rar" -> "application/vnd.rar";
            case "7z" -> "application/x-7z-compressed";
            case "bcpio" -> "application/x-bcpio";
            case "cpio" -> "application/x-cpio";
            case "dvi" -> "application/x-dvi";
            case "gtar" -> "application/x-gtar";
            case "hdf" -> "application/x-hdf";
            case "latex" -> "application/x-latex";
            case "nc", "cdf" -> "application/x-netcdf";
            case "sh", "shar" -> "application/x-shar";
            case "sv4cpio" -> "application/x-sv4cpio";
            case "sv4crc" -> "application/x-sv4crc";
            case "tar" -> "application/x-tar";
            case "tex" -> "application/x-tex";
            case "texi", "texinfo" -> "application/x-texinfo";
            case "t", "tr", "roff" -> "application/x-troff";
            case "man" -> "application/x-troff-man";
            case "me" -> "application/x-troff-me";
            case "ms" -> "application/x-troff-ms";
            case "avi" -> "application/x-troff-msvideo";
            case "ustar" -> "application/x-ustar";
            case "src", "wsrc" -> "application/x-wais-source";
            case "xml" -> "application/xml";
            case "zip" -> "application/zip";
            case "aac" -> "audio/aac";
            case "au", "snd" -> "audio/basic";
            case "flac" -> "audio/flac";
            case "m4a" -> "audio/mp4";
            case "mp2", "mp3" -> "audio/mpeg";
            case "oga", "ogg", "spx", "opus" -> "audio/ogg";
            case "aif", "aifc", "aiff" -> "audio/x-aiff";
            case "wav" -> "audio/x-wav";
            case "bmp" -> "image/bmp";
            case "gif" -> "image/gif";
            case "ief" -> "image/ief";
            case "jpe", "jpg", "jfif", "jpeg", "jfif-tbnl" -> "image/jpeg";
            case "png" -> "image/png";
            case "svg", "svgz" -> "image/svg+xml";
            case "tif", "tiff" -> "image/tiff";
            case "fpx", "fpix" -> "image/vnd.fpx";
            case "webp" -> "image/webp";
            case "ras" -> "image/x-cmu-rast";
            case "pnm" -> "image/x-portable-anymap";
            case "pbm" -> "image/x-portable-bitmap";
            case "pgm" -> "image/x-portable-graymap";
            case "ppm" -> "image/x-portable-pixmap";
            case "rgb" -> "image/x-rgb";
            case "xbm", "xpm" -> "image/x-xbitmap";
            case "xwd" -> "image/x-xwindowdump";
            case "mime" -> "message/rfc822";
            case "css" -> "text/css";
            case "csv" -> "text/csv";
            case "htm", "html" -> "text/html";
            case "js" -> "text/javascript";
            case "md", "markdown" -> "text/markdown";
            case "c", "h", "cc", "el", "pl", "py", "php", "txt", "adoc", "java", "text", "c++" -> "text/plain";
            case "tsv" -> "text/tab-separated-values";
            case "etx" -> "text/x-setext";
            case "mp4", "m4v" -> "video/mp4";
            case "mpe", "mpg", "mpeg" -> "video/mpeg";
            case "ogv" -> "video/ogg";
            case "qt", "mov" -> "video/quicktime";
            case "webm" -> "video/webm";
            case "movie", "mv" -> "video/x-sgi-movie";
            default -> null;
        };
    }

    /** The stream is where it was after this. */
    static String of(InputStream in) throws IOException {
        if (!in.markSupported()) return null;
        in.mark(16);
        int[] bytes = new int[16];
        for (int i = 0; i < 16; i++) bytes[i] = in.read();
        in.reset();
        if (begins(bytes, "\u00CA\u00FE\u00BA\u00BE")) return "application/java-vm";
        if (begins(bytes, "\u00AC\u00ED")) return "application/x-java-serialized-object";
        for (String html : new String[] {"<!", "<html", "<HTML", "<head", "<HEAD", "<body", "<BODY"}) if (begins(bytes, html)) return "text/html";
        if (begins(bytes, "<?xml ") || begins(bytes, "\u00EF\u00BB\u00BF<?x")) return "application/xml";
        if (begins(bytes, "\u00FE\u00FF") && isXml(bytes, 2, 1, 2) || begins(bytes, "\u00FF\u00FE") && isXml(bytes, 2, 0, 2)) return "application/xml";
        if (begins(bytes, "\0\0\u00FE\u00FF") && isXml(bytes, 4, 3, 4) || begins(bytes, "\u00FF\u00FE\0\0") && isXml(bytes, 4, 0, 4)) return "application/xml";
        if (begins(bytes, "GIF8")) return "image/gif";
        if (begins(bytes, "#def")) return "image/x-bitmap";
        if (begins(bytes, "! XPM2")) return "image/x-pixmap";
        if (begins(bytes, "\u0089PNG\r\n\u001A\n")) return "image/png";
        if (begins(bytes, "II*\0") || begins(bytes, "MM\0*")) return "image/tiff";
        if (begins(bytes, "\u00FF\u00D8\u00FF")) {
            if (bytes[3] == 0xE0 || bytes[3] == 0xEE) return "image/jpeg";
            boolean camera = bytes[3] == 0xE1 && bytes[6] == 'E' && bytes[7] == 'x' && bytes[8] == 'i' && bytes[9] == 'f' && bytes[10] == 0;
            return camera ? "image/jpeg" : null;
        }
        if (begins(bytes, ".snd") || begins(bytes, "dns.")) return "audio/basic";
        return begins(bytes, "RIFF") ? "audio/x-wav" : null;
    }

    private static boolean begins(int[] bytes, String text) {
        for (int i = 0; i < text.length(); i++) if (bytes[i] != text.charAt(i)) return false;
        return true;
    }

    /** Whether there is `<?x` in characters of `size` bytes, of which only one is not 0. */
    private static boolean isXml(int[] bytes, int from, int place, int size) {
        for (int i = 0; i < 3; i++) for (int k = 0; k < size; k++) if (bytes[from + i * size + k] != (k == place ? XML[i] : 0)) return false;
        return true;
    }
}
