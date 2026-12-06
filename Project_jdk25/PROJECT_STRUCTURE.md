# IMTIDAD Integrated Structure

## Review Queue
- `src/com/imtidad/view/ReviewQueue.fxml`
- `src/com/imtidad/controller/ReviewQueueController.java`
- `src/com/imtidad/contract/IReviewService.java`
- `src/com/imtidad/contract/IReviewRepository.java`
- `src/com/imtidad/service/ReviewService.java`
- `src/com/imtidad/dao/ReviewRepository.java`
- `src/model/ReviewQueueItem.java`

## Continuation & Lineage
- `src/com/imtidad/view/ProjectLineage.fxml`
- `src/com/imtidad/controller/ProjectLineageController.java`
- `src/com/imtidad/contract/ILineageService.java`
- `src/com/imtidad/contract/ILineageRepository.java`
- `src/com/imtidad/service/LineageService.java`
- `src/com/imtidad/dao/LineageRepository.java`
- `src/model/ContinuationRequestRecord.java`
- `src/model/LineageProjectNode.java`

## Integration points
- `ProjectPassport.fxml` now has **إرسال للمراجعة**.
- `ProjectService` can move a draft/changed project into `PENDING_REVIEW`.
- `ProjectListView.fxml` exposes Review Queue only to Reviewer/Admin and Admin only to Admin.
- `src/sql/imtidad_schema.sql` now includes `CONTINUATION_REQUEST_DETAIL` and idempotent reference seed data.
- Accepted continuation requests create a new independent DRAFT project and a `PROJECT_RELATION` row, so the original record is preserved.

## Database flow
Project draft → Submit for review → REVIEW → APPROVED / NEEDS_CHANGES

Project → Continuation request → Reviewer decision → Child project + PROJECT_RELATION
