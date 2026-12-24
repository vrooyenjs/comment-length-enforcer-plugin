package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** How a file type writes its comments, and how to read them. */
public enum Syntax {
    /** Java, read with JavaParser. */
    JAVA,
    /** {@code <!-- -->}, as in XML and HTML, but not in attribute values or CDATA. */
    MARKUP,
    /** Block comments between a slash-star and a star-slash, as in CSS, but not in strings. */
    SLASH_STAR,
    /** Whole lines after {@code #}, as in properties files. */
    HASH,
    /** {@code <# #>} blocks and {@code #} comments, as in PowerShell, with help as a doc. */
    POWERSHELL,
    /** {@code #} comments in a shell script, such as Bash, with doc comments on functions. */
    SHELL,
    /** TypeScript or JavaScript, as in Angular or React, with doc comments and inline templates. */
    TYPESCRIPT,
    /** {@code #} comments and docstrings in Python, with docstrings as docs. */
    PYTHON,
    /** C# line and block comments, with {@code ///} and {@code /** *}{@code /} XML docs. */
    CSHARP,
    /** {@code #} comments in YAML, but not in quoted strings or block scalars. */
    YAML,
    /**
     * Line and block comments outside strings, for Java snippets, Groovy, Jenkinsfiles and SCSS.
     */
    JAVA_TEXT,
    /** {@code //} and block comments in JSON, as in an Azure ARM template, but not in strings. */
    JSONC,
    /** {@code #}, {@code //} and block comments in HCL, as in Terraform, but not in strings. */
    HCL,
    /** {@code //} and block comments in Azure Bicep, but not in strings. */
    BICEP,
    /** An AWS CloudFormation template: read as JSON if it starts with a brace, else as YAML. */
    CLOUDFORMATION,
    /** No comments to read, as in plain text or a generated script such as {@code mvnw}. */
    NONE;

    /** The syntax of each file type that a project has unless it says otherwise. */
    public static final Map<String, Syntax> DEFAULTS =
            Map.ofEntries(
                    Map.entry("java", JAVA),
                    Map.entry("xml", MARKUP),
                    Map.entry("html", MARKUP),
                    Map.entry("csproj", MARKUP),
                    Map.entry("vcxproj", MARKUP),
                    Map.entry("sqlproj", MARKUP),
                    Map.entry("slnx", MARKUP),
                    Map.entry("props", MARKUP),
                    Map.entry("targets", MARKUP),
                    Map.entry("css", SLASH_STAR),
                    Map.entry("properties", HASH),
                    Map.entry("config", HASH),
                    Map.entry("gitignore", HASH),
                    Map.entry("gitattributes", HASH),
                    Map.entry("gitmodules", HASH),
                    Map.entry("dockerignore", HASH),
                    Map.entry("editorconfig", HASH),
                    Map.entry("npmrc", HASH),
                    Map.entry("npmignore", HASH),
                    Map.entry("toml", HASH),
                    Map.entry("cfg", HASH),
                    Map.entry("ini", HASH),
                    Map.entry("cmake", HASH),
                    Map.entry("mk", HASH),
                    Map.entry("Makefile", HASH),
                    Map.entry("makefile", HASH),
                    Map.entry("GNUmakefile", HASH),
                    Map.entry("Dockerfile", HASH),
                    Map.entry("dockerfile", HASH),
                    Map.entry("NAMESPACE", HASH),
                    Map.entry("pl", HASH),
                    Map.entry("ps1", POWERSHELL),
                    Map.entry("psm1", POWERSHELL),
                    Map.entry("psd1", POWERSHELL),
                    Map.entry("sh", SHELL),
                    Map.entry("bash", SHELL),
                    Map.entry("zsh", SHELL),
                    Map.entry("ksh", SHELL),
                    Map.entry("ts", TYPESCRIPT),
                    Map.entry("tsx", TYPESCRIPT),
                    Map.entry("mts", TYPESCRIPT),
                    Map.entry("cts", TYPESCRIPT),
                    Map.entry("js", TYPESCRIPT),
                    Map.entry("jsx", TYPESCRIPT),
                    Map.entry("mjs", TYPESCRIPT),
                    Map.entry("cjs", TYPESCRIPT),
                    Map.entry("py", PYTHON),
                    Map.entry("pyi", PYTHON),
                    Map.entry("pyw", PYTHON),
                    Map.entry("cs", CSHARP),
                    Map.entry("csx", CSHARP),
                    Map.entry("yaml", YAML),
                    Map.entry("yml", YAML),
                    Map.entry("scss", JAVA_TEXT),
                    Map.entry("less", JAVA_TEXT),
                    Map.entry("jsh", JAVA_TEXT),
                    Map.entry("groovy", JAVA_TEXT),
                    Map.entry("gradle", JAVA_TEXT),
                    Map.entry("kts", JAVA_TEXT),
                    Map.entry("Jenkinsfile", JAVA_TEXT),
                    Map.entry("jenkinsfile", JAVA_TEXT),
                    Map.entry("json", JSONC),
                    Map.entry("jsonc", JSONC),
                    Map.entry("tf", HCL),
                    Map.entry("tfvars", HCL),
                    Map.entry("hcl", HCL),
                    Map.entry("tofu", HCL),
                    Map.entry("bicep", BICEP),
                    Map.entry("bicepparam", BICEP),
                    Map.entry("template", CLOUDFORMATION),
                    Map.entry("txt", NONE),
                    Map.entry("md", NONE),
                    Map.entry("LICENSE", NONE),
                    Map.entry("NOTICE", NONE),
                    Map.entry("mvnw", NONE),
                    Map.entry("gradlew", NONE),
                    Map.entry("cmd", NONE),
                    Map.entry("sln", NONE),
                    Map.entry("filters", NONE),
                    Map.entry("lock", NONE),
                    Map.entry("iml", NONE),
                    Map.entry("MF", NONE),
                    Map.entry("in", NONE),
                    Map.entry("typed", NONE),
                    Map.entry("DESCRIPTION", NONE),
                    Map.entry("Rproj", NONE),
                    Map.entry("Rbuildignore", NONE),
                    Map.entry("bat", NONE));

    /**
     * The comment blocks of a file in this syntax. A byte order mark at the start is dropped, and
     * each line ends with a line feed before the reader sees the text, so line ends never change
     * what the reader finds.
     *
     * @param file the file
     * @param raw its text
     * @return the blocks
     * @throws IllegalStateException if a Java file is not valid Java
     */
    public List<CommentBlock> read(Path file, String raw) {
        String text = raw.replaceFirst("^\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n');
        return switch (this) {
            case JAVA -> JavaComments.read(file, text);
            case MARKUP -> MarkupComments.read(file, text);
            case SLASH_STAR -> CStyleComments.read(file, text, false);
            case HASH -> runs(file, text, "#");
            case POWERSHELL -> PowerShellComments.read(file, text);
            case SHELL -> ShellComments.read(file, text);
            case TYPESCRIPT -> TypeScriptComments.read(file, text);
            case PYTHON -> PythonComments.read(file, text);
            case CSHARP -> CSharpComments.read(file, text);
            case YAML -> YamlComments.read(file, text);
            case JAVA_TEXT -> CStyleComments.read(file, text, true);
            case JSONC -> JsonComments.read(file, text);
            case HCL -> HclComments.read(file, text);
            case BICEP -> BicepComments.read(file, text);
            case CLOUDFORMATION ->
                    isJson(text) ? JsonComments.read(file, text) : YamlComments.read(file, text);
            case NONE -> List.of();
        };
    }

    /**
     * Whether a text is JSON rather than YAML: its first character, after any space, is a brace.
     *
     * @param text the text
     * @return true if it starts with a brace
     */
    private static boolean isJson(String text) {
        return text.stripLeading().startsWith("{");
    }

    /**
     * A file's type: the part of its name after the last dot, or the whole name if it has none.
     *
     * @param file the file
     * @return for example {@code xml} for {@code pom.xml}, or {@code gitignore}
     */
    public static String typeOf(Path file) {
        String name = Objects.toString(file.getFileName(), "");
        return name.substring(name.lastIndexOf('.') + 1);
    }

    /**
     * The comments that fill whole lines after a marker; lines that follow each other are one
     * block. A {@code #!} line is not a comment.
     *
     * @param file the file
     * @param text its text
     * @param marker the marker at the start of each line
     * @return the blocks
     */
    private static List<CommentBlock> runs(Path file, String text, String marker) {
        List<CommentBlock> blocks = new ArrayList<>();
        String[] lines = text.split("\\R", -1);
        StringBuilder run = new StringBuilder();
        int start = 0;
        for (int i = 0; i <= lines.length; i++) {
            String line = i < lines.length ? lines[i].strip() : "";
            if (line.startsWith(marker) && !line.startsWith("#!")) {
                if (run.isEmpty()) {
                    start = i + 1;
                }
                run.append(line.substring(marker.length()).strip()).append('\n');
            } else if (!run.isEmpty()) {
                blocks.add(
                        new CommentBlock(file, start, CommentKind.OTHER, run.toString().strip()));
                run.setLength(0);
            }
        }
        return blocks;
    }
}
