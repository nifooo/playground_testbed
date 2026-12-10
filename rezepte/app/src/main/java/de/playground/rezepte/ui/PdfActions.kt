package de.playground.rezepte.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider

/** PDF teilen / speichern – muss außerhalb von Menüs erzeugt werden (Launcher überlebt das Schließen). */
class PdfActions(val share: () -> Unit, val save: () -> Unit)

@Composable
fun rememberPdfActions(vm: RecipeViewModel, doc: PdfDoc, subject: String): PdfActions {
    val ctx = LocalContext.current
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.savePdf(doc, uri)
    }
    return PdfActions(
        share = {
            vm.createPdf(doc) { f ->
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, subject)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(send, "PDF teilen"))
            }
        },
        save = { saver.launch(vm.pdfFileName(doc)) },
    )
}
