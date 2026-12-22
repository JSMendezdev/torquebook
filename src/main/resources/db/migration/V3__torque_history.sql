-- V3: the workshop torque calculators write to the same history as the expression calculator.
--
-- "kind" says which calculator made the line. Rows that exist already are expression lines,
-- so the new column starts as EXPRESSION for them. A torque line has no radians/degrees mode,
-- so angle_mode may now be empty, but only for a torque line. The result is longer for a
-- torque line (three units, e.g. "101.7 N·m; 75.0 ft·lb; 900.0 in·lb").
--
-- Like V1 and V2, this runs unchanged on H2 and PostgreSQL.

alter table calc_entry add column kind varchar(20) default 'EXPRESSION' not null;
alter table calc_entry alter column angle_mode drop not null;
alter table calc_entry alter column result set data type varchar(120);

alter table calc_entry add constraint ck_calc_entry_kind check (
    (kind = 'EXPRESSION' and angle_mode is not null) or (kind = 'TORQUE' and angle_mode is null));
