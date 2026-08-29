/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Objects;

/**
 * A dialog: the screen Java shows when a server has a question to ask.
 *
 * <p>A title, a line of text under it, and a list of buttons. It is Java's own answer to the thing
 * every Bedrock server does constantly and Java servers used to have to fake with a chest full of
 * named items - and since 1.21.6 there is no need to fake it.
 *
 * <p>The dialog is written <strong>inline</strong>, which is what makes this possible at all. A
 * dialog is normally a datapack registry entry, and this side has no datapack: {@code Dialog}'s codec
 * is {@code ByteBufCodecs.holder(Registries.DIALOG, ...)}, so a zero where the registry index would
 * be is followed by the whole dialog as NBT. Nothing has to be declared in advance and nothing has to
 * be regenerated per version - the same road the sound packet takes.
 *
 * <p>Every button carries a {@code minecraft:dynamic/custom} action naming an id of this project's
 * own. The client sends that id straight back in {@code custom_click_action} when the button is
 * pressed, so the answer needs no state kept anywhere: the id <em>is</em> the answer.
 *
 * <p>The exit button is not decoration. {@code ButtonListDialog.onCancel} is its action, so a player
 * who presses Escape produces the same packet as one who pressed the button - which matters because
 * the server that asked is waiting for an answer either way, and a Bedrock server waits for ever.
 */
public final class Java776Dialog {
    private static final int TAG_END = 0;
    private static final int TAG_BYTE = 1;
    private static final int TAG_INT = 3;
    private static final int TAG_STRING = 8;
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;

    /** How wide a button is drawn, which is the width the game's own dialogs use. */
    private static final int BUTTON_WIDTH = 150;
    /** The most buttons one dialog may carry, which is a bound on a backend rather than on Java. */
    public static final int MAX_BUTTONS = 128;

    private Java776Dialog() {
    }

    /**
     * One button: what it says, what it says on hover, and the id it answers with.
     *
     * <p>{@code tooltip} is null for a button that says all it has to say on its face. A button with
     * no {@code actionId} is drawn and does nothing, which is what a form's decoration becomes.
     */
    public record Button(Java776Text label, Java776Text tooltip, String actionId) {
        public Button(Java776Text label, String actionId) {
            this(label, null, actionId);
        }

        public Button {
            Objects.requireNonNull(label, "label");
        }
    }

    /**
     * A dialog with a list of choices in it, as the NBT a {@code show_dialog} carries.
     *
     * @param body     the line under the title, or null for a dialog that asks in its title alone
     * @param exit     the way out, whose action is also what an Escape produces
     */
    public static byte[] multiAction(
            Java776Text title,
            Java776Text body,
            List<Button> buttons,
            Button exit
    ) throws JavaProtocolException {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(buttons, "buttons");
        if (buttons.isEmpty() || buttons.size() > MAX_BUTTONS) {
            throw new IllegalArgumentException("a dialog carries 1.." + MAX_BUTTONS + " buttons");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(512);
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(TAG_COMPOUND);    // the unnamed root every 776 packet carries NBT in
            writeString(out, "type", "minecraft:multi_action");
            writeComponent(out, "title", title);
            if (body != null) {
                writeBody(out, body);
            }
            // A dialog that pauses must un-pause itself afterwards, and nothing on a server can
            // pause anyway; closing after the click is what a Bedrock form does.
            writeByte(out, "pause", 0);
            writeByte(out, "can_close_with_escape", 1);
            writeString(out, "after_action", "close");
            // One column, so the choices read as a list the way a Bedrock form's buttons do.
            writeInt(out, "columns", 1);
            writeButtons(out, "actions", buttons);
            if (exit != null) {
                out.writeByte(TAG_COMPOUND);
                out.writeUTF("exit_action");
                writeButtonBody(out, exit);
            }
            out.writeByte(TAG_END);
        } catch (IOException exception) {
            throw new JavaProtocolException("Unable to encode a dialog", exception);
        }
        return bytes.toByteArray();
    }

    private static void writeBody(DataOutputStream out, Java776Text body) throws IOException {
        out.writeByte(TAG_LIST);
        out.writeUTF("body");
        out.writeByte(TAG_COMPOUND);
        out.writeInt(1);
        writeString(out, "type", "minecraft:plain_message");
        writeComponent(out, "contents", body);
        out.writeByte(TAG_END);
    }

    private static void writeButtons(DataOutputStream out, String name, List<Button> buttons)
            throws IOException {
        out.writeByte(TAG_LIST);
        out.writeUTF(name);
        out.writeByte(TAG_COMPOUND);
        out.writeInt(buttons.size());
        for (Button button : buttons) {
            writeButtonBody(out, button);
        }
    }

    /** One button's fields and its terminator, without the tag header a caller has written. */
    private static void writeButtonBody(DataOutputStream out, Button button) throws IOException {
        writeComponent(out, "label", button.label());
        if (button.tooltip() != null) {
            writeComponent(out, "tooltip", button.tooltip());
        }
        writeInt(out, "width", BUTTON_WIDTH);
        if (button.actionId() != null) {
            out.writeByte(TAG_COMPOUND);
            out.writeUTF("action");
            writeString(out, "type", "minecraft:dynamic/custom");
            writeString(out, "id", button.actionId());
            out.writeByte(TAG_END);
        }
        out.writeByte(TAG_END);
    }

    /**
     * A text component as a named field.
     *
     * <p>{@link Java776Text#toNbt()} produces the unnamed root a packet carries on its own - a tag
     * type byte and then the value - so the named field is that with its own type byte kept and a
     * name put after it. <b>The type is read from the root rather than assumed</b>: a plain literal
     * is a string and a styled one is a compound, and writing a string under a compound tag is a
     * document no client can read.
     */
    private static void writeComponent(DataOutputStream out, String name, Java776Text text)
            throws IOException {
        byte[] root;
        try {
            root = text.toNbt();
        } catch (JavaProtocolException exception) {
            throw new IOException(exception);
        }
        out.writeByte(root[0]);
        out.writeUTF(name);
        out.write(root, 1, root.length - 1);
    }

    private static void writeString(DataOutputStream out, String name, String value)
            throws IOException {
        out.writeByte(TAG_STRING);
        out.writeUTF(name);
        out.writeUTF(value);
    }

    private static void writeByte(DataOutputStream out, String name, int value) throws IOException {
        out.writeByte(TAG_BYTE);
        out.writeUTF(name);
        out.writeByte(value);
    }

    private static void writeInt(DataOutputStream out, String name, int value) throws IOException {
        out.writeByte(TAG_INT);
        out.writeUTF(name);
        out.writeInt(value);
    }
}
