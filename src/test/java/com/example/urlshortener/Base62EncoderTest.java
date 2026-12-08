package com.example.urlshortener;

import com.example.urlshortener.util.Base62Encoder;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Base62EncoderTest {

    @Test
    void generatesCodeOfRequestedLength() {
        assertThat(Base62Encoder.generate(7)).hasSize(7);
    }

    @Test
    void usesOnlyBase62Characters() {
        for (int i = 0; i < 1000; i++) {
            assertThat(Base62Encoder.generate(7)).matches("[0-9A-Za-z]{7}");
        }
    }

    @Test
    void rejectsNonPositiveLength() {
        assertThatThrownBy(() -> Base62Encoder.generate(0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
