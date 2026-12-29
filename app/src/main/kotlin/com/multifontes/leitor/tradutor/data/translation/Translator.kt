// Tradução de página de mangá no aparelho (função 1 da 1.4.0).
//
// Caminho prioritário desta versão (modo mais simples da pesquisa):
// OCR com ML Kit Text Recognition (modelos bundled, já dentro do APK) +
// tradução com ML Kit Translate (modelo baixado sob demanda via Play
// Services, gerido pelo ModelDownloader) + overlay tocável na UI — sem
// inpainting nem typesetting embutido.
//
// Fluxo da UI (1.0.7 — automático):
//   1. Ao abrir a página, o ReaderViewModel traduz sozinho:
//      translatePageAuto() deteta o idioma com ML Kit Language
//      Identification (modelo bundled, sem internet) e traduz para
//      PT-BR. O botão "Traduzir página" continua lá, mas já não é
//      preciso tocar nele.
//   2. Se o modelo de tradução do idioma detetado ainda não estiver
//      baixado, baixa sozinho na primeira vez (o progresso aparece em
//      modelDownloadProgress()); sem rede, a tradução falha com erro
//      em português claro — nunca com a página marcada como traduzida.
//   3. translatePageAuto() devolve as caixas normalizadas 0..1; a UI
//      desenha o overlay por cima da página. Se a página já estiver
//      em português, sourceLang == targetLang ("pt") e a UI mostra
//      "Esta página já está em português" em vez de traduzir.
//
// Tudo corre no aparelho, sem servidor: OCR bundled + deteção de
// idioma bundled + modelo de tradução local. Requer Google Play
// Services no aparelho (ML Kit Translate).
package com.multifontes.leitor.tradutor.data.translation

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.flow.Flow

/**
 * API pública da tradução para a UI. Uma instância serve para qualquer par
 * de idiomas: o par é dado em cada chamada e guardado como "par atual"
 * para o [isModelReady] sem argumentos.
 */
interface Translator {

    /**
     * Traduz uma página. OCR + tradução linha a linha. Se o modelo de
     * tradução do par ainda não estiver baixado, baixa-o primeiro (o
     * progresso aparece em [modelDownloadProgress]).
     *
     * @param bitmap página tal como o leitor a tem (qualquer resolução).
     * @param sourceLang idioma original, tag BCP-47 (ex.: "ja", "ko",
     *   "zh", "en"). "pt-BR" vira "pt".
     * @param targetLang idioma de destino, por omissão "pt".
     * @throws UnsupportedTranslationLanguageException se o par não for
     *   suportado pelo ML Kit Translate.
     * @throws IllegalStateException se o download do modelo falhar.
     */
    suspend fun translatePage(
        bitmap: Bitmap,
        sourceLang: String,
        targetLang: String = "pt",
    ): TranslationResult

    /**
     * Traduz uma página detetando o idioma sozinho (1.0.7 — é o que
     * o leitor usa ao abrir a página).
     *
     * OCR (latim primeiro; se encontrar pouco texto, tenta japonês,
     * coreano e chinês e fica com o que encontrar mais texto) ->
     * deteção do idioma no texto detetado (ML Kit Language
     * Identification, modelo bundled — funciona sem internet) ->
     * tradução para [targetLang], com o modelo a baixar sozinho se
     * faltar (o progresso aparece em [modelDownloadProgress]).
     *
     * Se o idioma detetado já for o de destino, devolve as caixas
     * com `translatedText == originalText` e `sourceLang ==
     * targetLang` — a UI mostra "Esta página já está em português"
     * em vez de traduzir. Se o OCR não encontrar texto, devolve
     * caixas vazias com `sourceLang == "und"`.
     *
     * @throws UnsupportedTranslationLanguageException se o par
     *   detetado não for suportado pelo ML Kit Translate.
     * @throws IllegalStateException se o download do modelo falhar.
     */
    suspend fun translatePageAuto(
        bitmap: Bitmap,
        targetLang: String = "pt",
    ): TranslationResult

    /**
     * true se o modelo de tradução do par atual (último par usado em
     * [translatePage] ou [ensureModelsDownloaded]; por omissão "en"->"pt")
     * já está baixado no aparelho. O OCR está sempre pronto (bundled).
     */
    suspend fun isModelReady(): Boolean

    /**
     * Progresso do download do modelo de tradução do par atual: 0f
     * enquanto baixa, 1f quando pronto. O ML Kit não expõe progresso em
     * bytes — não há valores intermédios.
     */
    fun modelDownloadProgress(): Flow<Float>
}

/** Implementação com ML Kit (OCR bundled + Translate sob demanda). */
class MlKitTranslator(
    private val modelDownloader: ModelDownloader,
) : Translator {

    @Volatile
    private var currentSourceLang: String = "en"

    @Volatile
    private var currentTargetLang: String = "pt"

    /**
     * Garante o modelo de tradução do par (baixa se faltar). O
     * [translatePage] já chama isto sozinho; a UI usa este método quando
     * quer pré-baixar o modelo (ex.: ao abrir os ajustes) sem traduzir.
     */
    suspend fun ensureModelsDownloaded(
        sourceLang: String,
        targetLang: String,
        requireWifi: Boolean = false,
    ) {
        val source = TranslationLanguages.baseTag(sourceLang)
        val target = TranslationLanguages.baseTag(targetLang)
        currentSourceLang = source
        currentTargetLang = target
        modelDownloader.ensureTranslateModel(source, target, requireWifi)
    }

    override suspend fun isModelReady(): Boolean {
        val source = currentSourceLang
        val target = currentTargetLang
        return modelDownloader.isTranslateModelDownloaded(source, target)
    }

    override fun modelDownloadProgress(): Flow<Float> {
        return modelDownloader.translationProgress
    }

    override suspend fun translatePage(
        bitmap: Bitmap,
        sourceLang: String,
        targetLang: String,
    ): TranslationResult {
        val source = TranslationLanguages.baseTag(sourceLang)
        val target = TranslationLanguages.baseTag(targetLang)
        if (!TranslationLanguages.isSupportedPair(source, target)) {
            throw UnsupportedTranslationLanguageException("$source -> $target")
        }
        currentSourceLang = source
        currentTargetLang = target

        // Valida as tags no ML Kit antes de gastar tempo com OCR: se uma
        // tag não existir no Translate, fromLanguageTag devolve null (ou
        // lança IllegalArgumentException) e o par é rejeitado.
        val sourceCode: String
        val targetCode: String
        try {
            sourceCode = TranslateLanguage.fromLanguageTag(source)
                ?: throw UnsupportedTranslationLanguageException("$source -> $target")
            targetCode = TranslateLanguage.fromLanguageTag(target)
                ?: throw UnsupportedTranslationLanguageException("$source -> $target")
        } catch (e: IllegalArgumentException) {
            throw UnsupportedTranslationLanguageException("$source -> $target")
        }

        // Modelo de tradução primeiro (baixa se faltar); OCR é bundled.
        modelDownloader.ensureTranslateModel(source, target)

        val pageWidth = bitmap.width
        val pageHeight = bitmap.height
        val ocrText = runOcr(bitmap, source)
        val lines = flattenLines(ocrText, pageWidth, pageHeight)
        if (lines.isEmpty()) {
            return TranslationResult(
                boxes = emptyList(),
                sourceLang = source,
                targetLang = target,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                fullOriginalText = "",
                fullTranslatedText = "",
            )
        }

        return translateLines(lines, source, target, pageWidth, pageHeight)
    }

    override suspend fun translatePageAuto(
        bitmap: Bitmap,
        targetLang: String,
    ): TranslationResult {
        val target = TranslationLanguages.baseTag(targetLang)
        val pageWidth = bitmap.width
        val pageHeight = bitmap.height

        // 1. OCR: latim primeiro; se encontrar pouco texto (página
        // em japonês/coreano/chinês — o latim só apanha os SFX),
        // tenta os outros reconhecedores e fica com o que encontrar
        // mais texto.
        val (script, ocrText) = runOcrAuto(bitmap)
        val lines = flattenLines(ocrText, pageWidth, pageHeight)
        if (lines.isEmpty()) {
            return TranslationResult(
                boxes = emptyList(),
                sourceLang = "und",
                targetLang = target,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                fullOriginalText = "",
                fullTranslatedText = "",
            )
        }

        // 2. Deteção do idioma no texto detetado (modelo bundled —
        // funciona sem internet). Sem deteção fiável, cai no idioma
        // do reconhecedor que encontrou o texto (ex.: japonês).
        val fullText = lines.joinToString("\n") { line -> line.text }
        val detected = detectLanguage(fullText)
            ?: scriptDefaultLanguage(script)
        val source = TranslationLanguages.baseTag(detected)
        currentSourceLang = source
        currentTargetLang = target

        // 3. Já está no idioma de destino: nada para traduzir — a UI
        // distingue pelo sourceLang == targetLang.
        if (source == target) {
            return TranslationResult(
                boxes = lines.map { line ->
                    TextBox(
                        originalText = line.text,
                        translatedText = line.text,
                        rect = line.rect,
                        detectedLanguage = line.detectedLanguage,
                    )
                },
                sourceLang = source,
                targetLang = target,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                fullOriginalText = fullText,
                fullTranslatedText = fullText,
            )
        }
        if (!TranslationLanguages.isSupportedPair(source, target)) {
            throw UnsupportedTranslationLanguageException("$source -> $target")
        }

        // 4. Modelo de tradução primeiro (baixa sozinho se faltar).
        modelDownloader.ensureTranslateModel(source, target)
        return translateLines(lines, source, target, pageWidth, pageHeight)
    }

    /** Traduz as linhas detetadas, uma a uma, e monta o resultado. */
    private suspend fun translateLines(
        lines: List<OcrLine>,
        source: String,
        target: String,
        pageWidth: Int,
        pageHeight: Int,
    ): TranslationResult {
        // Valida as tags no ML Kit antes de traduzir: se uma tag não
        // existir no Translate, fromLanguageTag devolve null (ou lança
        // IllegalArgumentException) e o par é rejeitado.
        val sourceCode: String
        val targetCode: String
        try {
            sourceCode = TranslateLanguage.fromLanguageTag(source)
                ?: throw UnsupportedTranslationLanguageException("$source -> $target")
            targetCode = TranslateLanguage.fromLanguageTag(target)
                ?: throw UnsupportedTranslationLanguageException("$source -> $target")
        } catch (e: IllegalArgumentException) {
            throw UnsupportedTranslationLanguageException("$source -> $target")
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceCode)
            .setTargetLanguage(targetCode)
            .build()
        val translator = Translation.getClient(options)
        try {
            val boxes = ArrayList<TextBox>(lines.size)
            for (line in lines) {
                val translated = translator.translate(line.text).awaitTask()
                boxes.add(
                    TextBox(
                        originalText = line.text,
                        translatedText = translated,
                        rect = line.rect,
                        detectedLanguage = line.detectedLanguage,
                    ),
                )
            }
            return TranslationResult(
                boxes = boxes,
                sourceLang = source,
                targetLang = target,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                fullOriginalText = lines.joinToString("\n") { line -> line.text },
                fullTranslatedText = boxes.joinToString("\n") { box -> box.translatedText },
            )
        } finally {
            translator.close()
        }
    }

    /**
     * OCR automático: reconhecedor latino primeiro; se encontrar pouco
     * texto, tenta japonês, coreano e chinês e fica com o que
     * encontrar mais texto. Uma página em inglês (ou português) tem
     * sempre muito texto latino — o limiar só deixa passar páginas
     * cuja escrita não é latina (ou só com onomatopeias).
     */
    private suspend fun runOcrAuto(bitmap: Bitmap): Pair<OcrScript, Text> {
        val latin = runOcr(bitmap, "en")
        if (latin.text.trim().length >= MIN_LATIN_CHARS_FOR_AUTO_DETECT) {
            return OcrScript.LATIN to latin
        }
        var bestScript = OcrScript.LATIN
        var bestText = latin
        var bestChars = latin.text.trim().length
        for (lang in listOf("ja", "ko", "zh")) {
            val text = runOcr(bitmap, lang)
            val chars = text.text.trim().length
            if (chars > bestChars) {
                bestScript = TranslationLanguages.ocrScriptFor(lang)
                bestText = text
                bestChars = chars
            }
        }
        return bestScript to bestText
    }

    /** Idioma detetado pelo ML Kit Language Identification, ou null. */
    private suspend fun detectLanguage(text: String): String? {
        if (text.isBlank()) return null
        val identifier = LanguageIdentification.getClient()
        return try {
            val code = identifier.identifyLanguage(text).awaitTask()
            if (code.isBlank() || code == "und") null else code
        } catch (e: Exception) {
            null
        } finally {
            runCatching { identifier.close() }
        }
    }

    /** Idioma por omissão do reconhecedor que encontrou o texto. */
    private fun scriptDefaultLanguage(script: OcrScript): String {
        return when (script) {
            OcrScript.LATIN -> "en"
            OcrScript.JAPANESE -> "ja"
            OcrScript.KOREAN -> "ko"
            OcrScript.CHINESE -> "zh"
        }
    }

    /** Uma linha de OCR com a caixa já normalizada 0..1. */
    private data class OcrLine(
        val text: String,
        val rect: RectF,
        val detectedLanguage: String?,
    )

    companion object {
        /**
         * Mín. de caracteres latinos para confiar no OCR latino na
         * deteção automática (1.0.7): uma página em inglês ou
         * português tem sempre muito texto latino; abaixo disto, a
         * página é provavelmente de outra escrita (o latim só
         * apanha as onomatopeias) e vale tentar japonês/coreano/
         * chinês.
         */
        const val MIN_LATIN_CHARS_FOR_AUTO_DETECT = 20
    }

    /** Corre o OCR na página e devolve o texto estruturado do ML Kit. */
    private suspend fun runOcr(bitmap: Bitmap, sourceLang: String): Text {
        val script = TranslationLanguages.ocrScriptFor(sourceLang)
        val recognizer = createRecognizer(script)
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            return recognizer.process(image).awaitTask()
        } finally {
            recognizer.close()
        }
    }

    private fun createRecognizer(script: OcrScript): TextRecognizer {
        return when (script) {
            OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            OcrScript.JAPANESE -> TextRecognition.getClient(
                JapaneseTextRecognizerOptions.Builder().build(),
            )
            OcrScript.KOREAN -> TextRecognition.getClient(
                KoreanTextRecognizerOptions.Builder().build(),
            )
            OcrScript.CHINESE -> TextRecognition.getClient(
                ChineseTextRecognizerOptions.Builder().build(),
            )
        }
    }

    /**
     * Achata blocos -> linhas. Uma linha vira uma caixa de overlay: é a
     * unidade certa para mangá (uma fala ocupa quase sempre 1-2 linhas e o
     * toque numa linha mostra a tradução dela). Linhas sem texto ou sem
     * caixa são ignoradas.
     */
    private fun flattenLines(text: Text, pageWidth: Int, pageHeight: Int): List<OcrLine> {
        val lines = ArrayList<OcrLine>()
        for (block in text.textBlocks) {
            val blockLanguage = block.recognizedLanguage
            for (line in block.lines) {
                val rawText = line.text.trim()
                if (rawText.isEmpty()) {
                    continue
                }
                val box = line.boundingBox ?: continue
                val width = pageWidth.toFloat()
                val height = pageHeight.toFloat()
                val rect = RectF(
                    box.left / width,
                    box.top / height,
                    box.right / width,
                    box.bottom / height,
                )
                lines.add(OcrLine(rawText, rect, blockLanguage))
            }
        }
        return lines
    }
}
