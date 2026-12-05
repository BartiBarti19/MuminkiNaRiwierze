import './AddMarkerButton.css'
import addMarkerButton from '../assets/add_marker_button.png'

function AddMarkerButton() {
    return (
        <button className=' z-[1000]'>
            <img className='add-marker-button-icon' src={addMarkerButton} />
        </button>
    )
}

export default AddMarkerButton;
