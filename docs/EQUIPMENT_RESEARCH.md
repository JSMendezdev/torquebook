# Equipment records: how four CMMS products do it

Research for TorqueBook Step 4 (equipment registration). Research only; no design yet.
Sources are public help-center pages read in Nov 2026. Vendors change their screens often, so
treat field names as "as documented at the time".

Labels: **[DOCUMENTED]** = stated on a public page (URL given). **[INFERRED]** = my reading of
what the pages imply. **[RECOMMENDED]** = my suggestion for TorqueBook, not a decision.

**Limits of this research.** I did not create accounts, use any reverse-engineering tool, or
look at the products' code or traffic. Fiix's help site returned "403 Forbidden" to my page
reader, so the Fiix findings come from search-result summaries of its help pages, not full
pages; I note this on each one. UpKeep and Limble pages do not say which add-form fields are
required, so "required" is unknown for them. I did not watch demo videos.

**Project state checked first.** I ran `./mvnw test` myself: 104 tests, 0 failures, BUILD
SUCCESS. The permission table I proposed earlier is in REQUIREMENTS.md (last commit `1c4309b`);
this document does not repeat it, only compares to it.

---

## 1. MaintainX

- **Fields** [DOCUMENTED] https://help.getmaintainx.com/create-an-asset
  - **Name** is the only required field (max 255 chars). Everything else is optional:
    Location, Criticality (Critical / Important / Normal), Description, **Serial number**
    and Year (default custom fields), **Manufacturer**, **Model** (needs a Manufacturer first),
    Teams in charge, QR Code/Barcode, **Asset Type** (free text, for filtering/reporting),
    Vendors, Parts, **Parent Asset**.
  - No separate "asset ID" field: the barcode/QR code is the identifier. A new asset defaults
    to **Online**; status is changed by editing it.
  - Statuses: Online, Offline (planned/unplanned downtime), Do Not Track.
    https://help.getmaintainx.com/about-assets
- **Structure** [DOCUMENTED] Parent-child hierarchy (root asset with child components);
  Location is a separate thing (a facility or building). Portable assets can be moved, and an
  audit log records it. Teams in charge link equipment to a team.
- **History/task links** [DOCUMENTED] Assets connect work orders, parts, vendors and teams.
  The page does not describe the detail-page tabs. (about-assets above)
- **Who can create/edit/delete** [DOCUMENTED] https://help.getmaintainx.com/user-roles-and-permissions
  Administrator and Full User: create, view, edit, change status. Delete: Administrator any;
  Full User only assets they created. Requester: none. Custom roles (Enterprise) can split
  Create/Edit/Delete and limit Edit/Delete to "assets the user created".
- **UI** [DOCUMENTED] One creation form; saved filters on the list; export. Search and sort
  options are not described on the page I read.

## 2. Fiix (findings from search summaries; direct page fetch was blocked)

- **Fields** [DOCUMENTED] https://helpdesk.fiixsoftware.com/hc/en-us/articles/9833527997972 and
  https://helpdesk.fiixsoftware.com/hc/en-us/articles/211107603-Add-equipment
  - **Code**: unique identifier, required in the import template. **Category** (for filtering;
    required if you use barcodes), **Parent**, **Make**, **Model**, **Serial Number**.
  - I did not see a "Name" field quoted [INFERRED: one exists]. I found no documented
    Online/Offline status field in these results.
- **Structure** [DOCUMENTED] (Add-equipment page) You choose an asset type when adding:
  facility, equipment or tool. Documented levels: Region > Site > Facility > Equipment >
  Tools/parts. Equipment is placed under a parent equipment OR at a location. A "use parent
  location" toggle copies the parent's address.
- **History/task links** [DOCUMENTED] Assets can be added to work orders and scheduled
  maintenance (help-center titles: "Add an asset to a work order", "multi-asset scheduled
  maintenance"). Details of the history view not read.
- **Who can create/edit/delete** [DOCUMENTED] https://helpdesk.fiixsoftware.com/hc/en-us/articles/42176625317652-Asset-permissions
  Permission is a checkbox per action on the Assets list page: Access, New, Edit, Print,
  Delete, Export, Import; the single-asset page has Access, Save, Print, Import. Admins
  assign these to user groups. Default groups: Technicians view assets; Logistics can edit.
- **UI** [DOCUMENTED] Assets > All Assets > New; hierarchy view; bulk CSV import.

## 3. UpKeep

- **Fields** [DOCUMENTED] https://help.onupkeep.com/en/articles/4658340-how-to-add-use-assets
  Name, description, **model**, **serial number**, **category**; "Set Location" and "Set Parent
  Asset" under "Structure and Settings". Required fields, status and QR/barcode are not stated
  on that page. Custom asset fields are Enterprise-only:
  https://help.onupkeep.com/en/articles/5708540-how-to-create-edit-and-remove-custom-asset-fields
- **Structure** [DOCUMENTED] Up to four levels (asset, child, grandchild, great-grandchild).
  Assets do not need a location. A child under a different location appears only there.
- **History/task links** [DOCUMENTED] Work orders are tied to the asset and location chosen
  when created. Renaming an asset renames it on past work orders; changing an asset's location
  does NOT change the location on existing work orders. Child work orders do not roll up to the
  parent unless filters include lower levels.
- **Who can create/edit/delete** [DOCUMENTED] https://help.onupkeep.com/en/articles/5866996-upkeep-user-type-capabilities-matrix
  Create Asset: Admin, Limited Admin, Tech, Limited Tech all "full". Edit: Admin full; Tech and
  Limited Tech "partial". Delete: Admin full; others partial. View Only / Request Only: none.
  "Partial" = "only view what they've created or been assigned to". Delete is permanent.
  Location-based permissions can be applied to any user type.
  https://help.onupkeep.com/en/articles/6699722-location-based-permissions-for-users-in-upkeep
- **UI** [DOCUMENTED] Fields tab to add custom fields; fields usable in filtering.

## 4. Limble CMMS

- **Fields** [DOCUMENTED] https://help.limblecmms.com/en/articles/6666246-how-to-add-assets
  Three default fields: **Make, Model, Category**. Everything else (serial number, etc.) is a
  **custom field** (Text, Number, Currency, Pictures, Videos, Documents, Date, Dropdown;
  type cannot change after creation). Which fields are required is not stated. No built-in
  status field is described.
- **Structure** [DOCUMENTED] Parent-child by Move Asset or drag and drop; moving a parent moves
  its whole hierarchy. https://help.limblecmms.com/en/articles/8828169-locations-vs-parent-assets
  says **locations limit user access** (roles are location-based) while **parent assets only
  organize equipment** and "do not limit users".
- **History/task links** [DOCUMENTED] Asset page tabs: PMs, WOs (open and completed work
  orders), Parts, Vendors, Log ("all the activity that has happened to the asset"), Children.
- **Who can create/edit/delete** [DOCUMENTED] https://help.limblecmms.com/en/articles/8583797-limble-permissions-library
  and the Default Roles page: separate numbered permissions. Add Assets (#60), Delete Assets
  (#61, also bulk #62) are Manager-only by default; Edit Asset Field Values (#66) is Technician
  and Manager; View Only is read-only. Deleted assets cannot be restored.
- **UI** [DOCUMENTED] Manage Assets page with up to 10 visible field columns; sort
  alphabetically or custom order; bulk import and bulk update.

---

## Comparison

**Fields common to all four** [DOCUMENTED/INFERRED]: a name (Fiix: [INFERRED]), model,
manufacturer/make, a category or type, a parent asset (hierarchy), and a link to work orders.
Serial number is built-in in MaintainX, Fiix and UpKeep, but in Limble only as a custom field.

**Important differences**
- **Identifier.** Fiix requires a unique **Code**. MaintainX has no code, only an optional
  barcode. UpKeep and Limble: not documented.
- **Status.** MaintainX has Online/Offline/Do Not Track. Fiix, UpKeep, Limble: not documented
  in what I read.
- **Two trees.** Limble states the idea most clearly: the *location* tree controls who can see
  what, while the *equipment* tree (parent/child) only organizes machines. Fiix and UpKeep
  blend the two (equipment sits under a parent or at a location).
- **Delete.** Always the most restricted action (Admin or Manager only, or "only what you
  created"), and in UpKeep and Limble it is permanent.
- **Custom fields.** Limble builds almost everything on them; UpKeep reserves them for
  Enterprise. Both are far beyond an MVP.

## What it means for TorqueBook

TorqueBook already has the "who can see what" tree: Business > Department > Work Center. That
plays the role of Limble's *locations*. Equipment is a different thing that sits *inside* a
work center. In SQL terms: two separate foreign keys (`work_center_id` for access scope, an
optional `parent_equipment_id` for machine hierarchy), not one tree doing both jobs. A
parent-child tree is like a self-referencing class in Java (a `Node` holding a `Node parent`);
it needs extra care (cycles, moving a branch), which is why it can wait.

Deleting is like `DELETE FROM` with cascades: past maintenance records would lose their
machine. Marking equipment "retired" instead (a status column, like a soft delete) keeps
Step 8's history intact. This matches why the products restrict deletion.

**[RECOMMENDED] First prototype (Step 4)**
- `business_id`, `work_center_id` (required: every machine lives in one work center).
- **Name** (required, the existing 100-char / trim / case-insensitive-unique-per-business rules).
- **Equipment code** (required, unique per business, same rules; the Fiix idea). Needed because
  your core workflow is "find an equipment item". *Decision for you: required, or optional?*
- Manufacturer, Model, Serial number: optional plain text, no uniqueness rule.
- **Status**: ACTIVE / OUT_OF_SERVICE / RETIRED. Retire instead of delete.
- Scoped list page with text search on name/code and filter by work center and status; a
  detail page. Permissions: apply your proposed table through `OrgScope` (department /
  work-center scope), creating on the equipment's work center.
- Seed four fictional machines matching the sample task cards (AC-200, BG-50, VF-12, HP-7).

**[RECOMMENDED] Postpone**
- Parent-child equipment hierarchy (add a nullable `parent_equipment_id` later).
- Category / asset type, criticality, custom fields, barcodes/QR, photos and files, vendors,
  parts, depreciation, bulk import, "teams in charge", per-asset user assignment.
- Hard delete (and any "delete" permission).
- The maintenance history tab (comes with Step 8; leave a place for it on the detail page).

**Open question about your proposed table [RECOMMENDED to decide before coding].** Three of
the four products allow "edit only what you created" style rules and keep deletion tighter than
editing. Your table lets a Department Manager edit and retire equipment in their department;
that is reasonable, but consider whether *retire* should be Administrator-only at first.
