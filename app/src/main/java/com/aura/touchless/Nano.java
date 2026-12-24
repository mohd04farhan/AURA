package com.aura.touchless;

import com.google.mlkit.genai.prompt.Generation;
import com.google.mlkit.genai.prompt.GenerateContentRequest;
import com.google.mlkit.genai.prompt.TextPart;
import com.google.mlkit.genai.prompt.java.GenerativeModelFutures;
import com.google.mlkit.genai.common.FeatureStatus;
import java.util.concurrent.TimeUnit;

/** Foreground drafting only. No screen data, app names or microphone recordings supplied. */
final class Nano {
    private static final String INSTRUCTION="""
        Translate the user's task into one line of at most four commands separated by ' then '.
        Only use these commands: tap LABEL, scroll down, scroll up, type TEXT.
        Use visible button labels literally. Do not add explanations, punctuation or quotation marks.
        Do not send, confirm, buy, delete, authorize, or handle credentials. Reply UNSUPPORTED for these.
        Example: Find weather in the search box -> tap Search then type weather
        User task:
        """;
    static String plan(String task) throws Exception {
        var client=Generation.INSTANCE.getClient();
        var model=GenerativeModelFutures.from(client);
        try {
            if(model.checkStatus().get(6,TimeUnit.SECONDS)!=FeatureStatus.AVAILABLE) return null;
            var builder=new GenerateContentRequest.Builder(new TextPart(INSTRUCTION+task));
            builder.setMaxOutputTokens(160);
            var request=builder.build();
            var result=model.generateContent(request).get(20,TimeUnit.SECONDS);
            return result.getCandidates().isEmpty() ? null : result.getCandidates().get(0).getText();
        } finally { client.close(); }
    }
}
