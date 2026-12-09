package io.github.skyglass.ddc.database.spi;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.ConnectionOpening.Step;

class ConnectionOpeningTest {
    @Test
    void isAValueOfItsStepConsumedBytesAndAnswer() {
        final byte[] answer = { 'S' };
        final ConnectionOpening opening = new ConnectionOpening(Step.ANSWER_AND_START_TLS, 8, answer);
        answer[0] = 'N';
        assertArrayEquals(new byte[] { 'S' }, opening.answer());
        assertNotSame(opening.answer(), opening.answer());
        assertEquals(new ConnectionOpening(Step.ANSWER_AND_START_TLS, 8, new byte[] { 'S' }), opening);
        assertEquals(new ConnectionOpening(Step.ANSWER_AND_START_TLS, 8, new byte[] { 'S' }).hashCode(),
                opening.hashCode());
        assertNotEquals(new ConnectionOpening(Step.ANSWER_AND_START_TLS, 8, new byte[] { 'N' }), opening);
        assertNotEquals(new ConnectionOpening(Step.START_TLS, 8, new byte[] { 'S' }), opening);
        assertNotEquals(new ConnectionOpening(Step.ANSWER_AND_START_TLS, 0, new byte[] { 'S' }), opening);
        final Object somethingElse = new Object();
        assertNotEquals(somethingElse, opening);
        assertEquals("ConnectionOpening[step=ANSWER_AND_START_TLS, consumed=8, answer=[83]]", opening.toString());
        assertEquals(new ConnectionOpening(Step.MORE_BYTES, 0, new byte[0]), ConnectionOpening.moreBytes());
    }
}
