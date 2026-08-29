/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.protocol.bedrock.data.command.CommandData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandEnumData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandOverloadData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandParam;
import org.cloudburstmc.protocol.bedrock.data.command.CommandParamData;
import org.cloudburstmc.protocol.bedrock.data.command.CommandParamType;
import org.cloudburstmc.protocol.bedrock.data.command.SoftEnumUpdateType;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateSoftEnumPacket;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ArgumentParser;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.CommandNode;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.CommandSuggestion;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ASK_SERVER;
import static org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.MAX_COMMAND_NODES;
import static org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.STRING_GREEDY;
import static org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.STRING_WORD;

/**
 * The backend's command list, as the graph a Java client completes from.
 *
 * <p>This is the one translation here that is a real join rather than a field copy, because the two
 * editions describe a command in shapes that do not correspond.
 *
 * <p><b>Bedrock sends a flat list of overloads; Java sends a graph.</b> A Bedrock command is a name
 * and a set of parameter lists, each parameter being a type, a name and whether it may be left out.
 * Java's is a tree of nodes hung off one root: a literal per command word, and under it the
 * arguments that may follow, each with the parser its value is read by. So an overload becomes a
 * chain, the chains of one command share its literal, and a node is marked runnable when everything
 * after it in its own chain is optional - which is how Java says what Bedrock says with a flag.
 *
 * <p><b>An enum is a set of words, and Java has no such parser.</b> Where the values are few they
 * become literal children, which is what gives a player the real thing: the values listed as they
 * type, and each one drawn as a word of the command rather than as a blank argument. Where they are
 * many - the item list, the block list - that would be thousands of nodes for one parameter, so the
 * parameter stays an argument and is marked {@code minecraft:ask_server}, and the values are
 * answered from here when the client asks.
 *
 * <p><b>Nothing asks the backend anything.</b> Bedrock has no completion request: its client
 * completes from this same list, locally. So the answers come from the list held here, and a
 * completion costs no round trip to the backend at all.
 *
 * <p><b>A soft enum is a set of words the backend changes as it runs</b>, and it changes them with a
 * packet of its own rather than by sending its command list again: a home after a home is set, a
 * warp after a warp is made. Those values are held here and updated from
 * {@code UpdateSoftEnumPacket}, and <em>the tree never has to be sent again for one</em> - a soft
 * enum is always left as an argument the client asks about rather than expanded into words, so a
 * changed value reaches the player through the next completion and nothing else.
 *
 * <p>What is deliberately not translated: Bedrock's chained subcommands, which are its own shape for
 * {@code /execute} and have no Java counterpart short of rebuilding that command's tree by hand;
 * and its parameter postfixes, which are a unit written after a number and which Java has no way to
 * describe.
 */
final class BedrockCommandTree {
    /**
     * How many values an enum may have before it is left as an argument rather than expanded.
     *
     * <p>A subcommand list is a handful; the item and block enums are thousands, and expanding one
     * of those would spend the whole node budget on a single parameter.
     */
    static final int MAX_INLINE_ENUM_VALUES = 64;

    /** How many completions one answer carries, which is far more than a client draws at once. */
    static final int MAX_SUGGESTIONS = 128;

    /** Bedrock's own flag for a command its client is not to show. */
    private static final CommandData.Flag HIDDEN = CommandData.Flag.HIDDEN_FROM_PLAYER;

    /**
     * How many soft enums, and how many values in one, this will carry.
     *
     * <p>The values arrive as additions the backend may send for as long as the session lasts, so
     * these are what stop a backend that only ever adds from growing this without limit.
     */
    static final int MAX_SOFT_ENUMS = 64;
    static final int MAX_SOFT_ENUM_VALUES = 1024;

    private List<CommandData> commands = List.of();

    /**
     * The values of each soft enum by name, which are the backend's to change while the player is
     * on it and are therefore held here rather than read off the command list every time.
     */
    private final Map<String, Set<String>> softEnums = new LinkedHashMap<>();

    /** Replaces the whole list, which is how the backend sends it. */
    void apply(AvailableCommandsPacket packet) {
        commands = List.copyOf(packet.getCommands());
        softEnums.clear();
        for (CommandData command : commands) {
            CommandOverloadData[] overloads = command.getOverloads();
            if (overloads == null) {
                continue;
            }
            for (CommandOverloadData overload : overloads) {
                CommandParamData[] parameters = overload.getOverloads();
                if (parameters == null) {
                    continue;
                }
                for (CommandParamData parameter : parameters) {
                    CommandEnumData data = parameter.getEnumData();
                    if (data == null || !data.isSoft() || data.getName() == null) {
                        continue;
                    }
                    // Seeded from the list itself, so an enum the backend never updates still
                    // completes from the values it was declared with.
                    replace(data.getName(), data.getValues() == null
                            ? Set.of() : data.getValues().keySet());
                }
            }
        }
    }

    /**
     * Applies one change to a soft enum's values.
     *
     * <p>This is how a command whose values are made up as the server runs stays complete-able. The
     * tree is not rebuilt and not resent: a soft enum is an argument the client asks about, so the
     * next completion is where the change is seen.
     *
     * <p>An enum the command list never mentioned is still recorded rather than refused - it costs
     * one entry and is simply never read if no parameter names it - because the alternative is
     * dropping a change on a name this side merely failed to notice.
     */
    void applySoftEnum(UpdateSoftEnumPacket packet) {
        CommandEnumData data = packet.getSoftEnum();
        SoftEnumUpdateType type = packet.getType();
        if (data == null || type == null || data.getName() == null || data.getName().isEmpty()) {
            return;
        }
        Set<String> changed = data.getValues() == null ? Set.of() : data.getValues().keySet();
        switch (type) {
            case ADD -> {
                Set<String> values = softEnums.get(data.getName());
                if (values == null) {
                    replace(data.getName(), changed);
                    return;
                }
                for (String value : changed) {
                    if (value != null && !value.isEmpty() && values.size() < MAX_SOFT_ENUM_VALUES) {
                        values.add(value);
                    }
                }
            }
            case REMOVE -> {
                Set<String> values = softEnums.get(data.getName());
                if (values != null) {
                    values.removeAll(changed);
                }
            }
            case REPLACE -> replace(data.getName(), changed);
        }
    }

    private void replace(String name, Set<String> values) {
        if (!softEnums.containsKey(name) && softEnums.size() >= MAX_SOFT_ENUMS) {
            return;
        }
        Set<String> held = new LinkedHashSet<>();
        for (String value : values) {
            if (value != null && !value.isEmpty() && held.size() < MAX_SOFT_ENUM_VALUES) {
                held.add(value);
            }
        }
        softEnums.put(name, held);
    }

    /** Forgets the list, which is what leaving a backend means. */
    void clear() {
        commands = List.of();
        softEnums.clear();
    }

    boolean isEmpty() {
        return commands.isEmpty();
    }

    /**
     * The whole tree, root first.
     *
     * <p>The root is index 0 and every other node is allocated after it, so a child can be named
     * before the node holding it has been built.
     */
    List<CommandNode> nodes() {
        List<CommandNode> built = new ArrayList<>();
        built.add(null);    // reserved for the root, which needs its children first
        List<Integer> rootChildren = new ArrayList<>();
        Map<String, Integer> byName = new LinkedHashMap<>();
        for (CommandData command : commands) {
            if (command.getName() == null || command.getName().isEmpty()
                    || command.getFlags() != null && command.getFlags().contains(HIDDEN)) {
                continue;
            }
            if (byName.containsKey(command.getName()) || built.size() >= MAX_COMMAND_NODES) {
                continue;
            }
            int index = addCommand(built, command);
            if (index < 0) {
                continue;
            }
            byName.put(command.getName(), index);
            rootChildren.add(index);
        }
        // Aliases are added after every command exists, so one may point at another.
        for (CommandData command : commands) {
            Integer target = byName.get(command.getName());
            if (target == null || command.getAliases() == null) {
                continue;
            }
            for (String alias : command.getAliases().getValues().keySet()) {
                if (alias == null || alias.isEmpty() || byName.containsKey(alias)
                        || built.size() >= MAX_COMMAND_NODES) {
                    continue;
                }
                built.add(CommandNode.alias(alias, built.get(target).executable(), target));
                byName.put(alias, built.size() - 1);
                rootChildren.add(built.size() - 1);
            }
        }
        built.set(0, CommandNode.root(rootChildren));
        return List.copyOf(built);
    }

    /**
     * Adds one command and everything under it, and answers where its literal ended up.
     *
     * <p>The literal is built last, because it needs the indices of the chains hanging off it.
     */
    private int addCommand(List<CommandNode> built, CommandData command) {
        List<Integer> children = new ArrayList<>();
        boolean runnableAlone = false;
        CommandOverloadData[] overloads = command.getOverloads();
        if (overloads == null || overloads.length == 0) {
            runnableAlone = true;
        } else {
            for (CommandOverloadData overload : overloads) {
                CommandParamData[] parameters = overload.getOverloads();
                if (parameters == null || parameters.length == 0) {
                    runnableAlone = true;
                    continue;
                }
                if (parameters[0].isOptional()) {
                    runnableAlone = true;
                }
                List<Integer> chain = addChain(built, parameters, 0);
                if (chain.isEmpty()) {
                    // Out of node budget, or a parameter this side cannot describe: the command
                    // still exists and can still be typed, it merely has nothing under it.
                    continue;
                }
                children.addAll(chain);
            }
        }
        if (built.size() >= MAX_COMMAND_NODES) {
            return -1;
        }
        built.add(CommandNode.literal(command.getName(), runnableAlone, children));
        return built.size() - 1;
    }

    /**
     * Builds the nodes for one parameter and everything after it, and answers their indices.
     *
     * <p>Several indices come back for a parameter whose values were expanded: one literal per
     * value, each carrying the rest of the chain.
     */
    private List<Integer> addChain(
            List<CommandNode> built, CommandParamData[] parameters, int position) {
        if (position >= parameters.length || built.size() >= MAX_COMMAND_NODES) {
            return List.of();
        }
        CommandParamData parameter = parameters[position];
        boolean last = position == parameters.length - 1;
        // Runnable here when nothing after it is required, which is Java's way of saying that every
        // parameter beyond this one may be left out.
        boolean runnable = last || allOptionalFrom(parameters, position + 1);
        List<Integer> rest = addChain(built, parameters, position + 1);
        Set<String> inline = inlineValues(parameter);
        if (inline != null) {
            List<Integer> indices = new ArrayList<>(inline.size());
            for (String value : inline) {
                if (built.size() >= MAX_COMMAND_NODES) {
                    break;
                }
                built.add(CommandNode.literal(value, runnable, rest));
                indices.add(built.size() - 1);
            }
            return indices;
        }
        if (built.size() >= MAX_COMMAND_NODES) {
            return List.of();
        }
        ArgumentParser parser = parserFor(parameter, last);
        // A parser that eats the rest of the line can have nothing after it, so a chain that
        // continues past one is cut here rather than sent as nodes no client can reach.
        List<Integer> children = parser.isGreedy() ? List.of() : rest;
        String suggestions = parameter.getEnumData() == null ? null : ASK_SERVER;
        built.add(CommandNode.argument(
                nameOf(parameter, position), runnable, children, parser, suggestions));
        return List.of(built.size() - 1);
    }

    private static boolean allOptionalFrom(CommandParamData[] parameters, int from) {
        for (int index = from; index < parameters.length; index++) {
            if (!parameters[index].isOptional()) {
                return false;
            }
        }
        return true;
    }

    /** The values of an enum small enough to become literals, or null when it is not one. */
    private static Set<String> inlineValues(CommandParamData parameter) {
        CommandEnumData data = parameter.getEnumData();
        if (data == null || data.isSoft() || data.getValues() == null) {
            return null;
        }
        Set<String> values = new LinkedHashSet<>();
        for (String value : data.getValues().keySet()) {
            // A value with a space in it can be written as a literal and never matched, because a
            // literal is one word to the parser on the other end.
            if (value != null && !value.isEmpty() && value.indexOf(' ') < 0) {
                values.add(value);
            }
        }
        if (values.isEmpty() || values.size() > MAX_INLINE_ENUM_VALUES) {
            return null;
        }
        return values;
    }

    /** A parameter always has a name to Java, which draws it in the argument help. */
    private static String nameOf(CommandParamData parameter, int position) {
        String name = parameter.getName();
        return name == null || name.isEmpty() ? "argument" + position : name;
    }

    /**
     * The Java parser a Bedrock parameter is read by.
     *
     * <p>Every id and every properties blob here was read off the game encoding a node that uses the
     * parser; see {@link ArgumentParser}. The mapping itself is a judgement about what the parameter
     * means, and errs towards a plain word: a word parses anything without a space in it, so a
     * parameter mapped too narrowly draws a red line under something the backend would have
     * accepted, and one mapped to a word never does.
     *
     * <p>The greedy parsers - a message, and raw text - are only used for the last parameter of an
     * overload, because a parser that eats the rest of the line makes everything after it
     * unreachable.
     */
    private static ArgumentParser parserFor(CommandParamData parameter, boolean last) {
        if (parameter.getEnumData() != null) {
            // An enum too large to expand, or a soft one the backend changes as it goes: its values
            // are words, and they are offered when the client asks rather than listed in the tree.
            return ArgumentParser.string(STRING_WORD);
        }
        CommandParam type = parameter.getType();
        CommandParamType kind = type == null ? null : type.getParamType();
        if (kind == null) {
            return ArgumentParser.string(STRING_WORD);
        }
        return switch (kind) {
            case INT, WILDCARD_INT -> ArgumentParser.integer();
            case FLOAT, VALUE, R_VALUE -> ArgumentParser.floatNumber();
            case TARGET, STANDALONE_TARGET, WILDCARD_TARGET, NON_ID_TARGET ->
                    ArgumentParser.entity(false, false);
            case BLOCK_POSITION -> ArgumentParser.blockPosition();
            case POSITION -> ArgumentParser.position();
            case MESSAGE, MESSAGE_ROOT ->
                    last ? ArgumentParser.message() : ArgumentParser.string(STRING_WORD);
            case TEXT, TEXT_CONT, JSON ->
                    last ? ArgumentParser.string(STRING_GREEDY) : ArgumentParser.string(STRING_WORD);
            default -> ArgumentParser.string(STRING_WORD);
        };
    }

    /** What the client should be offered, and which characters of what it typed to replace. */
    record Completion(int start, int length, List<CommandSuggestion> suggestions) {
        static final Completion NONE = new Completion(0, 0, List.of());
    }

    /**
     * Answers one completion request.
     *
     * <p>{@code command} is the whole line as the client sent it, leading slash and all, and the
     * range answered is measured in that same string - which is what the client applies it to.
     *
     * <p>The word being completed is the last one, or an empty word at the end when the line ends in
     * a space. Completing the first word offers command names; completing any other one finds the
     * command, walks its overloads to the parameter at that position, and offers that parameter's
     * values.
     */
    Completion complete(String command) {
        if (command == null || !command.startsWith("/")) {
            return Completion.NONE;
        }
        int start = command.lastIndexOf(' ') + 1;
        if (start == 0) {
            start = 1;      // the slash is not part of the word
        }
        String prefix = command.substring(start);
        if (prefix.indexOf(' ') >= 0) {
            return Completion.NONE;
        }
        List<String> words = words(command.substring(1));
        // The word being completed is at this position among the words after the slash; a line
        // ending in a space is completing the word after the last one written.
        int position = command.endsWith(" ") ? words.size() : words.size() - 1;
        List<String> values = position <= 0
                ? commandNames(prefix)
                : parameterValues(words, position, prefix);
        if (values.isEmpty()) {
            return new Completion(start, prefix.length(), List.of());
        }
        List<CommandSuggestion> suggestions = new ArrayList<>(values.size());
        for (String value : values) {
            suggestions.add(new CommandSuggestion(value));
        }
        return new Completion(start, prefix.length(), suggestions);
    }

    private static List<String> words(String line) {
        List<String> words = new ArrayList<>();
        for (String word : line.split(" ", -1)) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return words;
    }

    /** Every command name and alias beginning with what has been typed. */
    private List<String> commandNames(String prefix) {
        Set<String> names = new LinkedHashSet<>();
        for (CommandData command : commands) {
            if (command.getFlags() != null && command.getFlags().contains(HIDDEN)) {
                continue;
            }
            offer(names, command.getName(), prefix);
            if (command.getAliases() != null) {
                for (String alias : command.getAliases().getValues().keySet()) {
                    offer(names, alias, prefix);
                }
            }
        }
        return List.copyOf(names);
    }

    /**
     * The values a parameter at one position may take, over every overload that reaches it.
     *
     * <p>An overload only contributes when the words already written agree with it: a word that a
     * previous parameter's enum does not list means that overload is not the one being typed. A
     * parameter with no enum agrees with anything, because nothing here can say otherwise.
     */
    private List<String> parameterValues(List<String> words, int position, String prefix) {
        String name = words.get(0);
        Set<String> values = new LinkedHashSet<>();
        for (CommandData command : commands) {
            if (!matchesName(command, name)) {
                continue;
            }
            CommandOverloadData[] overloads = command.getOverloads();
            if (overloads == null) {
                continue;
            }
            for (CommandOverloadData overload : overloads) {
                CommandParamData[] parameters = overload.getOverloads();
                if (parameters == null || parameters.length < position) {
                    continue;
                }
                if (!agreesSoFar(parameters, words, position)) {
                    continue;
                }
                for (String value : valuesOf(parameters[position - 1])) {
                    offer(values, value, prefix);
                    if (values.size() >= MAX_SUGGESTIONS) {
                        return List.copyOf(values);
                    }
                }
            }
        }
        return List.copyOf(values);
    }

    private static boolean matchesName(CommandData command, String name) {
        if (name.equalsIgnoreCase(command.getName())) {
            return true;
        }
        if (command.getAliases() == null) {
            return false;
        }
        for (String alias : command.getAliases().getValues().keySet()) {
            if (name.equalsIgnoreCase(alias)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the words already written could have come from this overload. */
    private boolean agreesSoFar(
            CommandParamData[] parameters, List<String> words, int position) {
        for (int index = 0; index < position - 1; index++) {
            Set<String> allowed = valuesOf(parameters[index]);
            if (allowed.isEmpty()) {
                continue;
            }
            String written = words.get(index + 1);
            boolean found = false;
            for (String value : allowed) {
                if (written.equalsIgnoreCase(value)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /**
     * The values a parameter may take right now.
     *
     * <p>A soft enum is read from what has been held and updated rather than from the command list,
     * because the list is the values it had when it was sent and those are the ones that go stale.
     */
    private Set<String> valuesOf(CommandParamData parameter) {
        CommandEnumData data = parameter.getEnumData();
        if (data == null) {
            return Set.of();
        }
        if (data.isSoft() && data.getName() != null) {
            Set<String> held = softEnums.get(data.getName());
            if (held != null) {
                return held;
            }
        }
        return data.getValues() == null ? Set.of() : data.getValues().keySet();
    }

    private static void offer(Set<String> into, String value, String prefix) {
        if (value == null || value.isEmpty() || into.size() >= MAX_SUGGESTIONS) {
            return;
        }
        if (value.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) {
            into.add(value);
        }
    }
}
