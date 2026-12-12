import java.text.SimpleDateFormat
import java.util.Date
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

// ===== Output file settings (edit these) =====
def outputName  = "FILE NAME"   // file name, with or without .csv
def appendDate  = true                  // true -> adds _yyyy-MM-dd to the name
def subfolder   = "Results"             // folder inside the project directory

// Number of images read at the same time. Set to 1 if QuPath runs out of memory.
int nThreads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1))
// =============================================

def classNames = ["Org mixed aggregate", "Unorg mixed aggregate", "T aggregate"]

def project = getProject()
if (project == null) {
    println "No project found."
    return
}

def dateString = new SimpleDateFormat("yyyy-MM-dd").format(new Date())

// Fix for QuPath returning a Path rather than a String
def projectDir = project.getPath().toAbsolutePath().toFile().getParentFile()

def resultsDir = new File(projectDir, subfolder)
if (!resultsDir.exists())
    resultsDir.mkdirs()

// Build the file name: strip .csv if typed, remove characters not allowed in file names
def baseName = outputName.trim().replaceAll(/(?i)\.csv$/, "").replaceAll(/[\\\/:*?"<>|]/, "_")
if (baseName.isEmpty())
    baseName = "Annotation_Counts"
def fileName = appendDate ? "${baseName}_${dateString}.csv" : "${baseName}.csv"
def outFile = new File(resultsDir, fileName)

// Count annotations per image in parallel.
// readHierarchy() loads only the saved objects; it does not open the image itself,
// which is what made readImageData() slow.
def pool = Executors.newFixedThreadPool(nThreads)
def futures = project.getImageList().collect { entry ->
    pool.submit({
        def imageName = entry.getImageName()
        def counts = classNames.collectEntries { [(it): 0] }

        if (entry.hasImageData()) {
            def hierarchy = entry.readHierarchy()
            for (ann in hierarchy.getAnnotationObjects()) {
                def name = ann.getPathClass()?.getName()
                if (name != null && counts.containsKey(name))
                    counts[name]++
            }
        }

        println "Processed: ${imageName}"
        return [imageName, counts]
    } as Callable)
}

try {
    // Results are written in project order, whatever order the images finish in
    outFile.withWriter("UTF-8") { writer ->
        writer.writeLine("Image,Classification,Count")
        for (future in futures) {
            def (imageName, counts) = future.get()
            def safeName = imageName.replace('"', '""')
            for (cls in classNames)
                writer.writeLine("\"${safeName}\",${cls},${counts[cls]}")
        }
    }
} finally {
    pool.shutdown()
}

println "Done: " + outFile.getAbsolutePath()
