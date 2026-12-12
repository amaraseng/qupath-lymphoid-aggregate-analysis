# qupath-lymphoid-aggregate-analysis
Groovy scripts for automated detection, classification, and quantification of lymphoid aggregates in whole-slide immunofluorescence images using QuPath (v0.6.0).

## Overview

This pipeline performs sequential image processing steps including channel setup, tissue detection, cell detection and classification, lymphoid aggregate detection, and aggregate classification.

Lymphoid aggregates are defined based on **lymphocyte populations only**, specifically:
- CD3+ T cells
- CD20+ B cells

Aggregates are classified as:
- **Org mixed aggregate** – organized B and T cell aggregate with a central CD20+ B cell core and a separate CD3+ T cell zone
- **Unorg mixed aggregate** – B and T cell aggregate without organized B/T zonation
- **T aggregate** – aggregate composed predominantly of T cells (<10% CD20+ cells)

---

## Requirements

- QuPath v0.6.0
- Whole-slide immunofluorescence images
- Pre-trained cell classifiers for:
  - CD3+ cells
  - CD20+ cells
- Pixel classifier named `Tissue_Detection` (see script 002)

---

## Pipeline Scripts

Scripts are designed to be run sequentially:

### Image Preprocessing
- `001_Set_channels.groovy`  
  Sets fluorescence channels for analysis.

- `002_Tissue_detect.groovy`  
  Detects tissue regions to restrict downstream analysis and creates a locked `Tissue` annotation. (Create a pixel classifier based on nuclear staining and name it `Tissue_Detection` before running this script.)

---

### Cell Detection and Classification
- `003_Cell_detection.groovy`  
  Performs cell segmentation.

- `004_Cell_classify.groovy`  
  Applies trained classifiers to identify CD3+ and CD20+ cells.

---

### Tissue and Aggregate Detection
- `005_Clean_up_Tissue.groovy`  
  Refines tissue annotations and removes artifacts. (Manually select artifacts and classify them as *Ignore before running.)

- `006_Detect_Aggregates.groovy`  
  Identifies candidate lymphoid aggregates based on local lymphocyte density: ≥12 CD3+ and/or CD20+ cells per 1,600 µm² (40 × 40 µm) tile.

- `007_Merge_Aggregates.groovy`  
  Merges adjacent high-density regions into aggregate structures.

- `008_Clean_up_Aggregates.groovy`  
  Removes aggregates smaller than the minimum area (6,245 µm²).

---

### Aggregate Classification
- `009_Classify_Lymphoid Aggregate.groovy`  
  Classifies each aggregate by its cellular composition and spatial organization. Lymphocytes are defined as CD3+ and CD20+ cells; the CD20+ fraction is calculated relative to all lymphocytes in the aggregate.

  | Class | Criteria |
  |---|---|
  | **Org mixed aggregate** | CD20+ fraction ≥10%; at least one central 80 × 80 µm subgrid with ≥100 CD20+ cells and CD20+ fraction ≥70% (B cell core); at least one 80 × 80 µm subgrid with ≥30 CD3+ cells and CD3+ fraction ≥40% (T cell zone); B cell core and T cell zone centroids ≥80 µm apart |
  | **Unorg mixed aggregate** | CD20+ fraction ≥10%, but does not meet Org mixed aggregate criteria |
  | **T aggregate** | CD20+ fraction <10% |

  A subgrid is considered central if its centre lies within 0.8 × the shorter side of the aggregate's bounding box from the aggregate centroid. Only subgrids whose centre lies inside the aggregate are evaluated.

---

### Quantification and Export
- `010_Batch_Count and export_Lymphoid ...groovy`  
  Batch processes all images in a project to:
  - Count Org mixed, Unorg mixed and T aggregates per image
  - Export counts as a CSV file (output file name is set at the top of the script)

---

## Methods Summary

Whole-slide images are partitioned into tiles, and lymphocyte density is calculated using CD3+ and CD20+ cells. High-density regions are merged to form candidate aggregates, which are filtered by size and then classified by cellular composition and spatial organization (B cell core and T cell zone).

Aggregate classification is restricted to **T cells and B cells**, reflecting lymphocyte-driven organization. Plasma cells are excluded from aggregate definition but may be analyzed separately.

---

## Usage

1. Open the image in QuPath
2. Run scripts sequentially (001 → 009) on each image
3. Ensure classifiers are loaded before running classification steps
4. Save all images, then run script 010 once for the whole project
5. Exported data are saved as CSV files in the project's `Results` folder for downstream analysis

---

## Output

- Aggregate counts per image, by class (Org mixed aggregate, Unorg mixed aggregate, T aggregate)
- Aggregate classifications stored as annotation classes in each image
- Cell composition metrics

---

## Notes

- Script parameters (e.g., tile size, lymphocyte density, minimum area, classification thresholds) are defined at the top of individual scripts.
- Aggregate definitions match Table S1 of the manuscript.
- Script 010 reads saved data; save each image before exporting.

---

## Version History

- **v1.1** – Renamed aggregate classes to Org mixed aggregate, Unorg mixed aggregate and T aggregate to match the manuscript. No change to detection or classification logic or thresholds.
- **v1.0** – Initial release.

---

## Citation

If you use these scripts, please cite:
[Manuscript citation]  
Zenodo DOI: [DOI]
