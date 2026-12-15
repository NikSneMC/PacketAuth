package ru.niksne.packetauth.storage.file;

import com.sshtools.jini.Data;
import com.sshtools.jini.INI;
import com.sshtools.jini.INIParseException;
import com.sshtools.jini.INIReader;
import com.sshtools.jini.INIWriter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

public final class IniFile {
    private static final INIReader READER = new INIReader.Builder()
        .withoutGlobalProperties()
        .withoutNestedSections()
        .withoutInlineComments()
        .withoutStringQuoting()
        .withoutMultilineStrings()
        .withoutLineContinuations()
        .withCaseSensitiveSections()
        .withCaseSensitiveKeys()
        .withEscapeMode(INI.EscapeMode.NEVER)
        .withMultiValueMode(INIReader.MultiValueMode.REPEATED_KEY)
        .withDuplicateKeysAction(INIReader.DuplicateAction.ABORT)
        .withDuplicateSectionAction(INIReader.DuplicateAction.MERGE)
        .build();
    private static final INIWriter WRITER = new INIWriter.Builder()
        .withIndent(0)
        .withStringQuoteMode(INIWriter.StringQuoteMode.NEVER)
        .withEscapeMode(INI.EscapeMode.NEVER)
        .build();
    private static final INIReader CONFIG_READER = new INIReader.Builder()
        .withoutGlobalProperties()
        .withCommentCharacter('#')
        .withQuoteCharacters('"')
        .withEscapeMode(INI.EscapeMode.NEVER)
        .withDuplicateSectionAction(INIReader.DuplicateAction.APPEND)
        .withMultiValueMode(INIReader.MultiValueMode.REPEATED_KEY)
        .withDuplicateKeysAction(INIReader.DuplicateAction.ABORT)
        .build();

    private IniFile() {}

    private static String content(Path path) throws IOException {
        return Files.readAllLines(path).stream()
            .map(line -> line.stripLeading().startsWith("#") ? "" : line)
            .collect(Collectors.joining("\n"));
    }

    public static Map<String, Map<String, String>> read(Path path) throws IOException {
        try {
            var document = READER.read(content(path));
            Map<String, Map<String, String>> sections = new LinkedHashMap<>();
            for (var section : document.sections().entrySet()) {
                Map<String, String> values = new LinkedHashMap<>();
                for (var entry : section.getValue()[0].values().entrySet()) {
                    if (entry.getValue().length != 1) {
                        throw new IOException("Expected key = value in " + path + " under [" + section.getKey() + "]");
                    }
                    values.put(entry.getKey(), entry.getValue()[0]);
                }
                sections.put(section.getKey(), values);
            }
            return sections;
        } catch (INIParseException e) {
            throw new IOException("Invalid PacketAuth INI file " + path + " at line " + (e.getLineNumber() + 1));
        }
    }

    public static Map<String, Map<String, String>> readConfig(Path path) throws IOException {
        return readConfig(Files.readString(path), path.toString());
    }

    static Map<String, Map<String, String>> readConfig(String content, String source) throws IOException {
        try {
            var sections = new TreeMap<String, Map<String, String>>(String.CASE_INSENSITIVE_ORDER);
            collectConfig(CONFIG_READER.read(content), "", sections, source);
            return sections;
        } catch (INIParseException e) {
            throw new IOException("Invalid PacketAuth INI file " + source + " at line " + (e.getLineNumber() + 1));
        }
    }

    private static void collectConfig(Data data, String prefix,
        Map<String, Map<String, String>> sections, String source) throws IOException {
        for (var entry : data.sections().entrySet()) {
            String name = prefix + entry.getKey();
            var values = sections.computeIfAbsent(name, ignored -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER));
            for (var section : entry.getValue()) {
                for (var property : section.values().entrySet()) {
                    if (property.getValue().length != 1) {
                        throw new IOException("Expected one value for " + property.getKey() + " under [" + name
                            + "] in " + source);
                    }
                    if (values.putIfAbsent(property.getKey(), property.getValue()[0]) != null) {
                        throw new IOException("Duplicate setting " + property.getKey() + " under [" + name + "] in " + source);
                    }
                }
                collectConfig(section, name + ".", sections, source);
            }
        }
    }

    public static void write(Path path, Map<String, Map<String, String>> sections) throws IOException {
        var document = new INI.Builder().withCaseSensitiveSections().withCaseSensitiveKeys().build();
        for (var section : sections.entrySet()) {
            var destination = document.create(section.getKey());
            for (var entry : section.getValue().entrySet()) {
                String value = entry.getValue();
                if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
                    throw new IOException("INI values must fit on one line");
                }
                destination.put(entry.getKey(), value);
            }
        }
        Files.writeString(path, WRITER.write(document));
    }

    public static Map<String, String> requireSection(
        Map<String, Map<String, String>> sections, String name
    ) throws IOException {
        var section = sections.get(name);
        if (section == null) {
            throw new IOException("Missing PacketAuth INI section [" + name + "]");
        }
        return section;
    }
}
