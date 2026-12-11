package cn.aip.core.chat.controller;

import cn.aip.core.runtime.memory.AsrClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * 语音转文字端点（前端语音输入用，OpenAI 兼容协议由 AsrClient 适配）。
 */
@RestController
@RequestMapping("/api/v1/asr")
@RequiredArgsConstructor
public class AsrController {

    private final AsrClient asrClient;

    /** 转写录音文件（multipart file）为文本。 */
    @PostMapping(value = "/transcribe",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> transcribe(@RequestParam("file") MultipartFile file) throws Exception {
        String text = asrClient.transcribe(file.getBytes(),
                file.getOriginalFilename() == null ? "audio.webm" : file.getOriginalFilename());
        return Map.of("text", text == null ? "" : text);
    }
}
