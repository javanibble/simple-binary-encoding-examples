package com.javanibble.module_11.section_02;

import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.Pipe;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javanibble.ledger.Posting;
import com.javanibble.ledger.PostingCodec;
import com.javanibble.ledger.PostingTransport;
import com.javanibble.module_11.support.SamplePostings;

/**
 * Module 11.2 – {@code PostingTransport}: SBE messages over NIO channels through one direct buffer.
 * <ul>
 *   <li>The same code sends over a pipe, a socket or a file: they are all byte channels.</li>
 *   <li>A channel may take or give fewer bytes than asked, so both sides loop.</li>
 *   <li>Fixed-size messages need no length prefix: the reader knows to wait for 41 bytes.</li>
 * </ul>
 * Add a length prefix (as in Module 6) as soon as messages vary in size.
 */
class ChannelTransportTest {

    @Test
    void aPostingCrossesAPipeUnchanged() throws IOException {
        Pipe pipe = Pipe.open();
        PostingTransport transport = new PostingTransport();

        transport.send(SamplePostings.salary(), pipe.sink());
        Posting received = transport.receive(pipe.source());

        assertThat(received).isEqualTo(SamplePostings.salary());
    }

    @Test
    void postingsArriveInTheOrderTheyWereSent() throws IOException {
        Pipe pipe = Pipe.open();
        PostingTransport sender = new PostingTransport();
        PostingTransport receiver = new PostingTransport();
        List<Posting> sent = SamplePostings.many(20, 3);

        for (Posting posting : sent) {
            sender.send(posting, pipe.sink());
        }
        List<Posting> received = new ArrayList<>();
        for (int i = 0; i < sent.size(); i++) {
            received.add(receiver.receive(pipe.source()));
        }

        assertThat(received).isEqualTo(sent);
    }

    @Test
    void aFileIsJustAnotherChannel(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("postings.bin");
        PostingTransport transport = new PostingTransport();

        try (FileChannel out = FileChannel.open(file, CREATE, WRITE)) {
            transport.send(SamplePostings.salary(), out);
            transport.send(SamplePostings.rent(), out);
        }
        List<Posting> read = new ArrayList<>();
        try (FileChannel in = FileChannel.open(file, READ)) {
            read.add(transport.receive(in));
            read.add(transport.receive(in));
        }

        assertThat(Files.size(file)).isEqualTo(2L * PostingCodec.ENCODED_LENGTH);
        assertThat(read).containsExactly(SamplePostings.salary(), SamplePostings.rent());
    }

    @Test
    void aChannelThatClosesMidPostingIsAnEof() throws IOException {
        Pipe pipe = Pipe.open();
        pipe.sink().write(ByteBuffer.wrap(new byte[10]));
        pipe.sink().close();

        assertThatThrownBy(() -> new PostingTransport().receive(pipe.source()))
                .isInstanceOf(EOFException.class)
                .hasMessage("Channel closed after 10 of 41 bytes");
    }
}
