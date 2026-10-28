package com.ruoyi.system.service.support;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.config.VppDeepSeekProperties;

/**
 * Minimal DeepSeek chat client for scheme drafting.
 */
@Component
public class VppDeepSeekClient
{
    @Autowired
    private VppDeepSeekProperties props;

    public boolean isReady()
    {
        return props.isReady();
    }

    public String chat(String systemPrompt, String userPrompt)
    {
        List<Map<String, String>> turns = new ArrayList<>();
        Map<String, String> user = new LinkedHashMap<>();
        user.put("role", "user");
        user.put("content", userPrompt);
        turns.add(user);
        return chatMessages(systemPrompt, turns);
    }

    /**
     * Multi-turn chat. turns = [{role:user|assistant, content:...}, ...]
     * System prompt is always prepended.
     */
    public String chatMessages(String systemPrompt, List<Map<String, String>> turns)
    {
        if (!props.isReady())
        {
            throw new ServiceException("DeepSeek 未配置：请在 application-local.yml 中填写 vpp.deepseek.api-key");
        }
        if (turns == null || turns.isEmpty())
        {
            throw new ServiceException("对话内容为空");
        }
        try
        {
            JSONObject body = new JSONObject();
            body.put("model", props.getModel());
            body.put("temperature", 0.4);
            JSONArray messages = new JSONArray();
            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", systemPrompt != null ? systemPrompt : "");
            messages.add(sys);
            int from = Math.max(0, turns.size() - 20);
            for (int i = from; i < turns.size(); i++)
            {
                Map<String, String> t = turns.get(i);
                if (t == null) continue;
                String role = t.get("role");
                String content = t.get("content");
                if (StringUtils.isEmpty(role) || StringUtils.isEmpty(content)) continue;
                if (!"user".equals(role) && !"assistant".equals(role)) continue;
                JSONObject m = new JSONObject();
                m.put("role", role);
                m.put("content", content);
                messages.add(m);
            }
            if (messages.size() < 2)
            {
                throw new ServiceException("有效对话轮次不足");
            }
            body.put("messages", messages);

            HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(props.getTimeoutMs(), 10000)))
                .build();
            String url = props.getBaseUrl().replaceAll("/$", "") + "/chat/completions";
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(Math.max(props.getTimeoutMs(), 10000)))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + props.getApiKey().trim())
                .POST(HttpRequest.BodyPublishers.ofString(body.toJSONString()))
                .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300)
            {
                throw new ServiceException("DeepSeek 调用失败 HTTP " + response.statusCode() + ": "
                    + StringUtils.substring(response.body(), 0, 300));
            }
            JSONObject root = JSON.parseObject(response.body());
            JSONArray choices = root.getJSONArray("choices");
            if (choices == null || choices.isEmpty())
            {
                throw new ServiceException("DeepSeek 返回空结果");
            }
            JSONObject msg = choices.getJSONObject(0).getJSONObject("message");
            String content = msg != null ? msg.getString("content") : null;
            if (StringUtils.isEmpty(content))
            {
                throw new ServiceException("DeepSeek 未返回内容");
            }
            return stripMarkdownNoise(content.trim());
        }
        catch (ServiceException e)
        {
            throw e;
        }
        catch (Exception e)
        {
            throw new ServiceException("DeepSeek 请求异常: " + e.getMessage());
        }
    }

    /**
     * 去掉模型常夹带的 Markdown 标记（界面按纯文本展示，** 会原样露出）。
     */
    public static String stripMarkdownNoise(String text)
    {
        if (StringUtils.isEmpty(text))
        {
            return text;
        }
        String s = text;
        // **bold** / __bold__
        s = s.replace("**", "").replace("__", "");
        // 行首标题 #
        s = s.replaceAll("(?m)^#{1,6}\\s*", "");
        // 残留的成对单星号加粗/斜体：*文字*
        s = s.replaceAll("(?<!\\*)\\*([^*\\n]+)\\*(?!\\*)", "$1");
        return s.trim();
    }

    /** Extract first JSON object from model text */
    public Map<String, Object> parseJsonObject(String text)
    {
        if (StringUtils.isEmpty(text))
        {
            throw new ServiceException("模型未返回可解析内容");
        }
        String raw = text.trim();
        if (raw.startsWith("```"))
        {
            int start = raw.indexOf('{');
            int end = raw.lastIndexOf('}');
            if (start >= 0 && end > start)
            {
                raw = raw.substring(start, end + 1);
            }
        }
        else
        {
            int start = raw.indexOf('{');
            int end = raw.lastIndexOf('}');
            if (start >= 0 && end > start)
            {
                raw = raw.substring(start, end + 1);
            }
        }
        JSONObject obj = JSON.parseObject(raw);
        if (obj == null)
        {
            throw new ServiceException("无法解析模型 JSON");
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (String key : obj.keySet())
        {
            map.put(key, obj.get(key));
        }
        return map;
    }

    public List<String> allowedAllocModes()
    {
        List<String> list = new ArrayList<>();
        list.add("BALANCED");
        list.add("INDUSTRY_FIRST");
        list.add("STORAGE_FIRST");
        list.add("CHARGE_FIRST");
        // 方案库新增的两种模式：不进候选清单模型就不知道，SCH-PRICE / SCH-CONSUME 等于白加
        list.add("PRICE_WEIGHT");
        list.add("CONSUME_FIRST");
        list.add("AI_PPO");
        return list;
    }
}
