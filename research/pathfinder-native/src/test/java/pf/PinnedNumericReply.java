package pf;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Test-only access to the accepted numeric entry point, without a separate threshold calculator. */
public final class PinnedNumericReply {
    private PinnedNumericReply() {}

    public static Map<String, Object> reply(Map<String, Object> request) throws IOException {
        return Json.parseObject(NumericMain.reply(Json.write(request).getBytes(StandardCharsets.UTF_8)));
    }
}
