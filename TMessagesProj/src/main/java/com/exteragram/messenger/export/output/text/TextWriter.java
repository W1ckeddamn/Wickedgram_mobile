package com.exteragram.messenger.export.output.text;

import com.exteragram.messenger.export.ExportFormat;
import com.exteragram.messenger.export.ExportSettings;
import com.exteragram.messenger.export.api.ExportData;
import com.exteragram.messenger.export.api.ExportParser;
import com.exteragram.messenger.export.output.AbstractWriter;
import com.exteragram.messenger.export.output.OutputFile;
import com.exteragram.messenger.export.output.Result;

import java.util.ArrayList;

/**
 * Plain text and Markdown export of chat messages into a single file.
 * Personal data, contacts, sessions, stories, profile pictures and other data are not written.
 */
public class TextWriter extends AbstractWriter {

    private final boolean markdown;
    private ExportSettings settings;
    private OutputFile output;
    private String mainFile;

    public TextWriter(boolean markdown) {
        this.markdown = markdown;
    }

    @Override
    public String mainFilePath() {
        return mainFile;
    }

    @Override
    public Result start(ExportSettings settings, OutputFile.Stats stats) {
        this.settings = settings;
        mainFile = settings.path + (markdown ? "messages.md" : "messages.txt");
        output = new OutputFile(mainFile, stats);
        return Result.SUCCESS;
    }

    @Override
    public Result writePersonal(ExportData.PersonalInfo data) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeUserpicsStart(int count) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeUserpicsSlice(ArrayList<ExportData.Photo> data) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeUserpicsEnd() {
        return Result.SUCCESS;
    }

    @Override
    public Result writeStoriesStart(int count) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeStoriesSlice(ExportData.StoriesSlice data) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeStoriesEnd() {
        return Result.SUCCESS;
    }

    @Override
    public Result writeProfileMusicStart(int count) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeProfileMusicSlice(ArrayList<ExportData.Message> data) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeProfileMusicEnd() {
        return Result.SUCCESS;
    }

    @Override
    public Result writeContactsList(ExportData.ContactsList data) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeSessionsList(ExportData.SessionsList data) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeOtherData(ExportData.File data) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeDialogsStart(ExportData.DialogsInfo data) {
        return Result.SUCCESS;
    }

    @Override
    public Result writeDialogStart(ExportData.DialogInfo data) {
        String name = ExportData.composeName(data.name, data.lastName);
        if (name.isEmpty()) {
            name = String.valueOf(data.bareId());
        }
        String header = markdown
                ? "# " + name + "\n\n"
                : name + "\n" + "=".repeat(Math.max(3, name.length())) + "\n\n";
        return output.writeBlock(header);
    }

    @Override
    public Result writeDialogSlice(ExportData.MessagesSlice data) {
        StringBuilder block = new StringBuilder();
        for (ExportData.Message message : data.list) {
            if (ExportParser.skipMessageByDate(message, settings)) {
                continue;
            }
            appendMessage(block, message, data.peers);
        }
        return block.length() == 0 ? Result.SUCCESS : output.writeBlock(block.toString());
    }

    @Override
    public Result writeDialogEnd() {
        return output.writeBlock("\n");
    }

    @Override
    public Result writeDialogsEnd() {
        return Result.SUCCESS;
    }

    @Override
    public Result finish() {
        return Result.SUCCESS;
    }

    private void appendMessage(StringBuilder block, ExportData.Message message, java.util.HashMap<Long, ExportData.Peer> peers) {
        ExportData.Peer from = peers.get(message.fromId);
        String sender = from != null ? from.name() : String.valueOf(message.fromId);
        if (sender == null || sender.isEmpty()) {
            sender = String.valueOf(message.fromId);
        }
        String time = ExportFormat.dateTime(message.date);
        if (markdown) {
            block.append("**").append(sender).append("**, ").append(time).append("\n\n");
        } else {
            block.append('[').append(time).append("] ").append(sender).append(":\n");
        }
        if (message.forwarded) {
            String origin = message.forwardedFromName == null || message.forwardedFromName.isEmpty()
                    ? String.valueOf(message.forwardedFromId) : message.forwardedFromName;
            block.append(markdown ? "> " : "  ").append("Forwarded from ").append(origin).append('\n');
        }
        if (message.replyToMsgId != 0) {
            block.append(markdown ? "> " : "  ").append("In reply to #").append(message.replyToMsgId).append('\n');
        }
        if (message.action != null) {
            block.append(markdown ? "_Service message_\n" : "  (service message)\n");
        }
        String text = renderText(message.text);
        if (!text.isEmpty()) {
            block.append(indent(text)).append('\n');
        }
        ExportData.File file = message.file();
        if (file != null && file.relativePath != null && !file.relativePath.isEmpty()) {
            block.append(markdown ? "[" + file.relativePath + "](" + file.relativePath + ")" : "  [file: " + file.relativePath + "]").append('\n');
        }
        block.append('\n');
    }

    private String indent(String text) {
        if (markdown) {
            return text;
        }
        return "  " + text.replace("\n", "\n  ");
    }

    private String renderText(ArrayList<ExportData.TextPart> parts) {
        StringBuilder result = new StringBuilder();
        for (ExportData.TextPart part : parts) {
            String text = part.text == null ? "" : part.text;
            if (!markdown) {
                result.append(text);
                continue;
            }
            switch (part.type) {
                case Bold -> result.append("**").append(text).append("**");
                case Italic -> result.append('*').append(text).append('*');
                case Strike -> result.append("~~").append(text).append("~~");
                case Code -> result.append('`').append(text).append('`');
                case Pre -> result.append("```\n").append(text).append("\n```");
                case TextUrl -> result.append('[').append(text).append("](").append(part.additional).append(')');
                default -> result.append(text);
            }
        }
        return result.toString();
    }
}
