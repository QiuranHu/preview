cmake_minimum_required(VERSION 3.22.1)
project(preview_pdf_engine LANGUAGES CXX)

set(PDFIUM_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../../third_party/pdfium")

add_library(pdfium SHARED IMPORTED)
set_target_properties(pdfium PROPERTIES
    IMPORTED_LOCATION "${PDFIUM_ROOT}/${ANDROID_ABI}/libpdfium.so"
    INTERFACE_INCLUDE_DIRECTORIES "${PDFIUM_ROOT}/include"
)

add_library(preview_pdf_engine SHARED
    pdfium_core.cpp
    pdfium_text.cpp
    pdfium_annot.cpp
)

target_include_directories(preview_pdf_engine PRIVATE
    "${PDFIUM_ROOT}/include"
)

find_library(log-lib log)
find_library(jnigraphics-lib jnigraphics)

target_link_libraries(preview_pdf_engine
    pdfium
    ${log-lib}
    ${jnigraphics-lib}
)
