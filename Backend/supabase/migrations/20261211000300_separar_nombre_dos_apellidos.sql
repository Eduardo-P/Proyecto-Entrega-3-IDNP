-- =====================================================================
-- Separación del nombre de Google en (nombre, apellidos).
-- Supabase Auth solo guarda el nombre completo (full_name), no el nombre de
-- pila y los apellidos por separado. Antes se tomaba la primera palabra como
-- nombre: «Eduardo Sebastián Portugal Portugal» quedaba como «Eduardo» +
-- «Sebastián Portugal Portugal». En Perú se usan dos apellidos, así que:
--   1 palabra   → nombre
--   2 palabras  → nombre + 1 apellido      («Edysson Quispe»)
--   3 o más     → el resto + 2 apellidos   («Eduardo Sebastián | Portugal Portugal»)
-- =====================================================================

create or replace function private.separar_nombre(p_completo text, out nombre text, out apellidos text)
language plpgsql immutable
as $$
declare
    v_partes text[] := regexp_split_to_array(btrim(coalesce(p_completo, '')), '\s+');
    v_n int := coalesce(array_length(v_partes, 1), 0);
    v_ap int;
begin
    if v_n = 0 or v_partes[1] = '' then
        nombre := '';
        apellidos := null;
        return;
    end if;
    v_ap := case when v_n >= 3 then 2 when v_n = 2 then 1 else 0 end;
    nombre := array_to_string(v_partes[1:v_n - v_ap], ' ');
    apellidos := nullif(array_to_string(v_partes[v_n - v_ap + 1:v_n], ' '), '');
end;
$$;
