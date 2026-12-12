import qupath.lib.objects.classes.PathClass

def imageData = getCurrentImageData()
def server = imageData.getServer()
def cal = server.getPixelCalibration()

double pxW = cal.getPixelWidthMicrons()
double pxH = cal.getPixelHeightMicrons()

// Output class names
String ORG_NAME   = "Org mixed aggregate"
String UNORG_NAME = "Unorg mixed aggregate"
String T_AGG_NAME = "T aggregate"

// Parameters
double subSizeUM = 80.0
int minCD20Cluster = 100
double minCD20FracOverall = 0.10
double minCD20FracSubgrid = 0.70
double centerFrac = 0.8

// T-cell zone parameters
int minCD3Cluster = 30
double minCD3FracSubgrid = 0.40
double minZoneSeparationUM = 80.0   // minimum distance between B-cell core and T-cell zone centroids

double subW = subSizeUM / pxW
double subH = subSizeUM / pxH
double minZoneSeparationPx = minZoneSeparationUM / Math.min(pxW, pxH)

// Classes
def orgClass   = PathClass.fromString(ORG_NAME)
def unorgClass = PathClass.fromString(UNORG_NAME)
def tAggClass  = PathClass.fromString(T_AGG_NAME)

// Pre-filter cells once: only keep CD3/CD20 cells
def lymphocyteCells = getCellObjects().findAll {
    def cls = it.getPathClass()?.getName()
    cls == "CD3" || cls == "CD20"
}

// Annotations to classify: unclassified aggregates ("Aggregate") and any
// previously classified aggregates, so the script can be re-run
def inputNames = ["Aggregate", ORG_NAME, UNORG_NAME, T_AGG_NAME] as Set

def aggregates = getAnnotationObjects().findAll {
    it.getPathClass()?.getName() in inputNames
}

aggregates.each { ann ->

    def roi = ann.getROI()

    double bx = roi.getBoundsX()
    double by = roi.getBoundsY()
    double bw = roi.getBoundsWidth()
    double bh = roi.getBoundsHeight()

    double roiCx = roi.getCentroidX()
    double roiCy = roi.getCentroidY()
    double roiScale = Math.min(bw, bh) * centerFrac

    // Collect lymphocytes inside this annotation
    def lymphocytes = []
    int cd20Count = 0

    for (cell in lymphocyteCells) {
        def cellROI = cell.getROI()
        double x = cellROI.getCentroidX()
        double y = cellROI.getCentroidY()

        // Fast reject by bounding box
        if (x < bx || x > bx + bw || y < by || y > by + bh)
            continue

        if (!roi.contains(x, y))
            continue

        def cls = cell.getPathClass()?.getName()
        boolean isCD20 = cls == "CD20"
        boolean isCD3 = cls == "CD3"

        lymphocytes << [x: x, y: y, isCD20: isCD20, isCD3: isCD3]

        if (isCD20)
            cd20Count++
    }

    int lymphocyteCount = lymphocytes.size()
    def newClass = tAggClass

    if (lymphocyteCount > 0 &&
        (cd20Count / (double) lymphocyteCount) >= minCD20FracOverall) {

        // Count lymphocytes per 80 x 80 µm subgrid
        def tileCounts = [:]

        for (c in lymphocytes) {
            int col = (int)((c.x - bx) / subW)
            int row = (int)((c.y - by) / subH)

            if (col < 0 || row < 0)
                continue

            String key = row + "_" + col

            if (!tileCounts.containsKey(key)) {
                double subCx = bx + (col + 0.5) * subW
                double subCy = by + (row + 0.5) * subH
                tileCounts[key] = [lymph: 0, cd20: 0, cd3: 0, cx: subCx, cy: subCy]
            }

            tileCounts[key].lymph++
            if (c.isCD20) tileCounts[key].cd20++
            if (c.isCD3)  tileCounts[key].cd3++
        }

        boolean hasCentralCD20Core = false
        def bZoneCenters = []
        def tZoneCenters = []

        for (entry in tileCounts.values()) {
            int lymphInSub = entry.lymph
            if (lymphInSub == 0)
                continue

            double subCx = entry.cx
            double subCy = entry.cy

            // Subgrid centroid must lie inside annotation
            if (!roi.contains(subCx, subCy))
                continue

            int cd20InSub = entry.cd20
            int cd3InSub = entry.cd3

            double cd20FracSub = cd20InSub / (double) lymphInSub
            double cd3FracSub = cd3InSub / (double) lymphInSub

            double dxCenter = subCx - roiCx
            double dyCenter = subCy - roiCy
            double distToCenter = Math.sqrt(dxCenter * dxCenter + dyCenter * dyCenter)

            // Central CD20-rich core candidate
            if (distToCenter <= roiScale &&
                cd20InSub >= minCD20Cluster &&
                cd20FracSub >= minCD20FracSubgrid) {
                hasCentralCD20Core = true
                bZoneCenters << [subCx, subCy]
            }

            // CD3-rich T-cell zone candidate
            if (cd3InSub >= minCD3Cluster &&
                cd3FracSub >= minCD3FracSubgrid) {
                tZoneCenters << [subCx, subCy]
            }
        }

        boolean hasSeparateTCellZone = false

        if (hasCentralCD20Core && !bZoneCenters.isEmpty() && !tZoneCenters.isEmpty()) {
            for (def bCenter : bZoneCenters) {
                for (def tCenter : tZoneCenters) {
                    double dx = bCenter[0] - tCenter[0]
                    double dy = bCenter[1] - tCenter[1]
                    double dist = Math.sqrt(dx * dx + dy * dy)

                    if (dist >= minZoneSeparationPx) {
                        hasSeparateTCellZone = true
                        break
                    }
                }
                if (hasSeparateTCellZone) break
            }
        }

        newClass = (hasCentralCD20Core && hasSeparateTCellZone) ? orgClass : unorgClass
    }

    ann.setPathClass(newClass)
}

fireHierarchyUpdate()

// Summary
int orgN = 0
int unorgN = 0
int tAggN = 0

for (ann in aggregates) {
    def name = ann.getPathClass()?.getName()
    if (name == ORG_NAME)
        orgN++
    else if (name == UNORG_NAME)
        unorgN++
    else if (name == T_AGG_NAME)
        tAggN++
}

print "Aggregate classification complete"
print "${ORG_NAME}: ${orgN}"
print "${UNORG_NAME}: ${unorgN}"
print "${T_AGG_NAME}: ${tAggN}"
