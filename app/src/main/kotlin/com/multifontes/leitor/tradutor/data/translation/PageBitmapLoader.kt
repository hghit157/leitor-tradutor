// Carrega o bitmap de uma página de mangá a partir da URL (Otaku Translate 1.0.0).
//
// O tradutor (MlKitTranslator) trabalha com Bitmap; o leitor tem URLs.
// Este loader faz a ponte com o Coil 2 (já dependência do app): baixa
// a imagem e devolve o bitmap em memória, sem hardware bitmap
// (o OCR do ML Kit não aceita bitmap de hardware).
package com.multifontes.leitor.tradutor.data.translation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Carrega páginas de mangá como Bitmap para o tradutor. */
class PageBitmapLoader(context: Context) {

    private val imageLoader = ImageLoader(context.applicationContext)

    /**
     * Baixa a página e devolve o bitmap. Lança Exception quando o
     * download falha ou a imagem não é um bitmap — nunca devolve null
     * nem um bitmap vazio disfarçado.
     */
    suspend fun loadBitmap(context: Context, url: String): Bitmap =
        withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context.applicationContext)
                .data(url)
                .allowHardware(false)
                .build()
            val result = imageLoader.execute(request)
            if (result !is SuccessResult) {
                throw Exception("Falha ao carregar a página: $url")
            }
            val drawable = result.drawable as? BitmapDrawable
                ?: throw Exception("A página não é uma imagem bitmap: $url")
            drawable.bitmap
        }
}
